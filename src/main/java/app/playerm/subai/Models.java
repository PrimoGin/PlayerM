package app.playerm.subai;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Các gói mô hình ("extension" kiểu 1): mỗi gói mô tả bằng JSON (tên, loại nghe/dịch, bộ chạy, các file cần tải
 * kèm cỡ và sha256). Gói có sẵn nằm trong catalog.json; gói người dùng thêm là file .json trong
 * &lt;dữ liệu&gt;/models/packs. File mô hình lưu ở &lt;dữ liệu&gt;/models/&lt;id&gt;.
 * Tải nối tiếp khi bị ngắt, giải nén gzip nếu cần, kiểm sha256 rồi mới coi là xong.
 */
public final class Models {

    /** Một file trong gói. size = -1: chưa biết trước cỡ (ghi file .ok sau khi kiểm sha). */
    public static final class Part {
        public final String name, url, sha256;
        public final long size, transfer;
        public final boolean gzip;
        /** File .zip: tải, kiểm sha, giải nén vào thư mục gói rồi xoá file zip (đánh dấu bằng &lt;tên&gt;.unzipped). */
        public final boolean unzip;

        Part(Map<String, Object> m) {
            unzip = Json.bool(m, "unzip", false);
            name = Json.str(m, "name", "");
            url = Json.str(m, "url", "");
            sha256 = Json.str(m, "sha256", "").toLowerCase();
            size = Json.num(m, "size", -1);
            gzip = Json.bool(m, "gzip", false);
            transfer = Json.num(m, "transfer", size);
        }
    }

    public static final class Pack {
        public final String id, title, kind, engine, use, license, fix, gpuNote;
        public final boolean hidden, louder, builtIn;
        public final List<String> languages = new ArrayList<>(), requires = new ArrayList<>();
        public final List<Part> files = new ArrayList<>();
        public final Map<String, Object> params;
        final Map<String, Object> raw;

        Pack(Map<String, Object> m, boolean builtIn) {
            raw = m;
            this.builtIn = builtIn;
            id = Json.str(m, "id", "");
            title = Json.str(m, "title", id);
            kind = Json.str(m, "kind", "asr");
            engine = Json.str(m, "engine", "");
            use = Json.str(m, "use", "");
            license = Json.str(m, "license", "");
            fix = Json.str(m, "fix", "");
            gpuNote = Json.str(m, "gpuNote", "");
            hidden = Json.bool(m, "hidden", false);
            louder = Json.bool(m, "louder", false);
            for (Object o : Json.list(m, "languages")) languages.add(String.valueOf(o));
            for (Object o : Json.list(m, "requires")) requires.add(String.valueOf(o));
            for (Object o : Json.list(m, "files")) if (o instanceof Map) files.add(new Part(cast(o)));
            Map<String, Object> p = Json.map(m, "params");
            params = p == null ? new LinkedHashMap<>() : p;
        }

        public String param(String k) { return Json.str(params, k, ""); }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Object o) { return (Map<String, Object>) o; }

    // ------------------------------------------------------------------ trạng thái tải

    private static final class Job {
        volatile long got, total;
        volatile boolean cancel, running;
        volatile String error = "";
        Thread thread;
    }

    private final File root;
    private final Map<String, Pack> packs = new LinkedHashMap<>();
    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    public Models(File dataDir) { this(dataDir, null); }

    /** [modelsDir]: thư mục mô hình Sơn chọn (Cài đặt), null = &lt;dữ liệu&gt;/models. */
    public Models(File dataDir, File modelsDir) {
        root = modelsDir != null ? modelsDir : new File(dataDir, "models");
        root.mkdirs();
        new File(root, "packs").mkdirs();
        reload();
    }

    public File root() { return root; }

    /** Đọc lại danh mục: gói có sẵn trước, rồi gói người dùng (cùng id thì gói người dùng thay gói có sẵn). */
    public synchronized void reload() {
        packs.clear();
        try (InputStream in = Models.class.getResourceAsStream("/subai/catalog.json")) {
            if (in != null) {
                Map<String, Object> cat = Json.obj(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                for (Object o : Json.list(cat, "packs")) if (o instanceof Map) add(new Pack(cast(o), true));
            }
        } catch (Exception e) {
            Log.w("Không đọc được danh mục mô hình có sẵn: " + e);
        }
        File[] user = new File(root, "packs").listFiles((d, n) -> n.toLowerCase().endsWith(".json"));
        if (user != null) for (File f : user) {
            try {
                add(new Pack(Json.obj(Files.readString(f.toPath(), StandardCharsets.UTF_8)), false));
            } catch (Exception e) {
                Log.w("Gói mô hình " + f.getName() + " sai: " + e.getMessage());
            }
        }
    }

    private void add(Pack p) {
        if (p.id.isEmpty() || !p.id.matches("[A-Za-z0-9._-]+") || p.files.isEmpty()) return;
        packs.put(p.id, p);
    }

    public synchronized Pack get(String id) { return packs.get(id); }

    public synchronized List<Pack> all() { return new ArrayList<>(packs.values()); }

    public File dir(Pack p) { return new File(root, p.id); }

    public File file(Pack p, String name) { return new File(dir(p), name); }

    /** Đủ mọi file (đúng cỡ, hoặc có file .ok khi cỡ chưa biết trước), kể cả các gói bắt buộc đi kèm. */
    public boolean ready(String id) {
        Pack p = get(id);
        if (p == null) return false;
        for (String r : p.requires) if (!ready(r)) return false;
        return partsReady(p);
    }

    private boolean partsReady(Pack p) {
        for (Part f : p.files) if (!partReady(p, f)) return false;
        return true;
    }

    private boolean partReady(Pack p, Part f) {
        File local = file(p, f.name);
        if (f.unzip) return new File(local.getPath() + ".unzipped").isFile();
        if (!local.isFile()) return false;
        if (f.size >= 0) return local.length() == f.size;
        File ok = new File(local.getPath() + ".ok");
        try {
            return ok.isFile() && Long.parseLong(Files.readString(ok.toPath()).trim()) == local.length();
        } catch (Exception e) {
            return false;
        }
    }

    public long onDisk(Pack p) { return size(dir(p)); }

    private static long size(File d) {
        long n = 0;
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) n += f.isDirectory() ? size(f) : f.length();
        return n;
    }

    private static void wipe(File d) {
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) { if (f.isDirectory()) wipe(f); else f.delete(); }
        d.delete();
    }

    /** Cỡ còn phải tải: file chưa có của gói và của các gói bắt buộc đi kèm (Hy-MT3 đã có, chỉ thiếu llama-server). */
    public long transferSize(Pack p) {
        long n = 0;
        for (String r : p.requires) {
            Pack rp = get(r);
            if (rp != null && rp != p) for (Part f : rp.files) if (!partReady(rp, f)) n += Math.max(0, f.transfer);
        }
        boolean any = false;
        for (Part f : p.files) if (!partReady(p, f)) { n += Math.max(0, f.transfer); any = true; }
        if (!any && n == 0) for (Part f : p.files) n += Math.max(0, f.transfer);
        return n;
    }

    /** Trạng thái để trang quản lý mô hình hiện. */
    public synchronized List<Object> describe() {
        List<Object> out = new ArrayList<>();
        for (Pack p : packs.values()) {
            Job j = jobs.get(p.id);
            Map<String, Object> m = Json.of(
                    "id", p.id, "title", p.title, "kind", p.kind, "engine", p.engine, "use", p.use, "gpuNote", p.gpuNote,
                    "license", p.license, "hidden", p.hidden, "builtIn", p.builtIn, "languages", p.languages,
                    "requires", p.requires, "ready", ready(p.id), "onDisk", onDisk(p), "download", transferSize(p),
                    "folder", dir(p).getAbsolutePath(),
                    "running", j != null && j.running,
                    "got", j == null ? 0 : j.got, "total", j == null ? 0 : j.total,
                    "error", j == null ? "" : j.error);
            out.add(m);
        }
        return out;
    }

    // ------------------------------------------------------------------ tải / dừng / xoá

    public synchronized void download(String id) {
        Pack p = packs.get(id);
        if (p == null) throw new IllegalArgumentException("Không có gói " + id);
        Job j = jobs.get(id);
        if (j != null && j.running) return;
        Job job = new Job();
        jobs.put(id, job);
        job.running = true;
        job.thread = new Thread(() -> run(p, job), "tai-" + id);
        job.thread.setDaemon(true);
        job.thread.start();
    }

    public synchronized void cancel(String id) {
        Job j = jobs.get(id);
        if (j != null) j.cancel = true;
    }

    /** Xoá file của gói (gói có sẵn vẫn còn trong danh mục để tải lại). */
    public void delete(String id) {
        cancel(id);
        Pack p = get(id);
        if (p == null) return;
        wipe(dir(p));
        synchronized (this) { jobs.remove(id); }
    }

    /** Thêm gói người dùng từ nội dung JSON (trang quản lý: "Thêm gói mô hình…"). */
    public String addUserPack(String json) throws IOException {
        Pack p = new Pack(Json.obj(json), false);
        if (p.id.isEmpty() || !p.id.matches("[A-Za-z0-9._-]+")) throw new IOException("Gói thiếu id hợp lệ (chỉ chữ, số, . _ -)");
        if (p.files.isEmpty()) throw new IOException("Gói không có file nào");
        if (!p.kind.equals("asr") && !p.kind.equals("mt") && !p.kind.equals("vad")) throw new IOException("kind phải là asr, mt hoặc vad");
        Files.writeString(new File(new File(root, "packs"), p.id + ".json").toPath(), json, StandardCharsets.UTF_8);
        reload();
        return p.id;
    }

    public void removeUserPack(String id) {
        delete(id);
        new File(new File(root, "packs"), id + ".json").delete();
        reload();
    }

    private void run(Pack p, Job job) {
        try {
            // các gói bắt buộc đi kèm (bộ cắt câu) tải trước
            for (String r : p.requires) {
                Pack rp = get(r);
                if (rp != null && !partsReady(rp)) fetchAll(rp, job);
            }
            fetchAll(p, job);
            job.error = "";
        } catch (Exception e) {
            job.error = job.cancel ? "Đã dừng" : (e.getMessage() == null ? e.toString() : e.getMessage());
            Log.w("Tải " + p.id + " lỗi: " + job.error);
        } finally {
            job.running = false;
        }
    }

    private void fetchAll(Pack p, Job job) throws Exception {
        File d = dir(p);
        d.mkdirs();
        long total = 0;
        for (Part f : p.files) total += Math.max(0, f.transfer);
        job.total = total;
        job.got = 0;
        long base = 0;
        long free = d.getUsableSpace();
        long need = 0;
        for (Part f : p.files) if (!file(p, f.name).isFile()) need += Math.max(f.size, f.transfer);
        if (need > 0 && free > 0 && free < need + 200_000_000L)
            throw new IOException("Ổ đĩa không đủ chỗ (cần khoảng " + (need / 1_000_000) + " MB)");
        // hai gói tải cùng lúc mà cần chung một gói (SenseVoice và Parakeet đều cần Silero VAD): người sau chờ người trước
        synchronized (LOCKS.computeIfAbsent(p.id, k -> new Object())) {
            for (Part f : p.files) {
                if (job.cancel) throw new IOException("Đã dừng");
                fetch(p, f, job, base);
                base += Math.max(0, f.transfer);
                job.got = base;
            }
        }
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Object> LOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    private void fetch(Pack p, Part f, Job job, long base) throws Exception {
        File out = file(p, f.name);
        if (!out.getCanonicalPath().startsWith(dir(p).getCanonicalPath() + File.separator))
            throw new IOException("tên file lạ trong gói: " + f.name);
        out.getParentFile().mkdirs();
        File unzipped = new File(out.getPath() + ".unzipped");
        if (f.unzip && unzipped.isFile()) return;
        if (out.isFile() && (f.size >= 0 ? out.length() == f.size : new File(out.getPath() + ".ok").isFile())) return;
        File part = new File(out.getPath() + (f.gzip ? ".gz.part" : ".part"));
        for (int attempt = 1; ; attempt++) {
            try {
                download(f.url, part, job, base);
                break;
            } catch (IOException e) {
                if (job.cancel || attempt >= 5) throw e;
                Log.w("Tải " + f.name + " lỗi, thử lại: " + e.getMessage());
                Thread.sleep(2000L * attempt);
            }
        }
        File tmp = new File(out.getPath() + ".tmp");
        String sha;
        if (f.gzip) {
            sha = copyHash(new GZIPInputStream(new BufferedInputStream(new FileInputStream(part), 1 << 20), 1 << 16), tmp);
        } else {
            sha = hash(part);
            tmp.delete();
            if (!part.renameTo(tmp)) throw new IOException("Không đổi tên được " + part);
        }
        if (!f.sha256.isEmpty() && !f.sha256.equals(sha)) {
            tmp.delete();
            part.delete();
            throw new IOException("Sai mã kiểm tra " + f.name + " (tải lại)");
        }
        part.delete();
        out.delete();
        if (!tmp.renameTo(out)) throw new IOException("Không đổi tên được " + out);
        if (f.size < 0) Files.writeString(new File(out.getPath() + ".ok").toPath(), String.valueOf(out.length()));
        if (f.unzip) {
            unzip(out, dir(p));
            out.delete();
            new File(out.getPath() + ".ok").delete();
            Files.writeString(unzipped.toPath(), "ok");
        }
    }

    /** Giải nén phẳng (bỏ thư mục con trong zip) vào [dir]. */
    private static void unzip(File zip, File dir) throws IOException {
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new BufferedInputStream(new FileInputStream(zip), 1 << 20))) {
            java.util.zip.ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = new File(e.getName().replace('\\', '/')).getName();
                if (name.isEmpty() || name.startsWith(".")) continue;
                File out = new File(dir, name);
                try (OutputStream o = new FileOutputStream(out)) { z.transferTo(o); }
            }
        }
    }

    /** Tải về [part], nối tiếp từ cuối file nếu đã có một phần. */
    private void download(String url, File part, Job job, long base) throws Exception {
        if (url.startsWith("file:")) {
            try (InputStream in = new FileInputStream(new File(URI.create(url)))) {
                try (OutputStream o = new FileOutputStream(part)) { in.transferTo(o); }
            }
            return;
        }
        long have = part.isFile() ? part.length() : 0;
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5))
                .header("User-Agent", "PlayerM-SubAI");
        if (have > 0) rb.header("Range", "bytes=" + have + "-");
        HttpResponse<InputStream> r = http.send(rb.build(), HttpResponse.BodyHandlers.ofInputStream());
        int code = r.statusCode();
        if (code == 416) { r.body().close(); return; }   // đã đủ
        if (code != 200 && code != 206) {
            r.body().close();
            throw new IOException("Máy chủ trả " + code + " khi tải " + url);
        }
        boolean append = code == 206 && have > 0;
        if (!append) have = 0;
        try (InputStream in = r.body(); RandomAccessFile raf = new RandomAccessFile(part, "rw")) {
            raf.setLength(have);
            raf.seek(have);
            byte[] buf = new byte[1 << 16];
            int n;
            long got = have;
            while ((n = in.read(buf)) > 0) {
                if (job.cancel) throw new IOException("Đã dừng");
                raf.write(buf, 0, n);
                got += n;
                job.got = base + got;
            }
        }
    }

    private static String hash(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 20)) {
            byte[] b = new byte[1 << 16];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
        }
        return hex(md.digest());
    }

    private static String copyHash(InputStream in, File out) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream i = in; OutputStream o = new FileOutputStream(out)) {
            byte[] b = new byte[1 << 16];
            int n;
            while ((n = i.read(b)) > 0) {
                md.update(b, 0, n);
                o.write(b, 0, n);
            }
        }
        return hex(md.digest());
    }

    static String hex(byte[] d) {
        StringBuilder s = new StringBuilder();
        for (byte x : d) s.append(String.format("%02x", x));
        return s.toString();
    }
}
