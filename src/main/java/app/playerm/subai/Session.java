package app.playerm.subai;

import com.k2fsa.sherpa.onnx.SpeechSegment;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Một phiên phụ đề AI cho một phim (chuyển từ readerPM AutoSub). Ba kiểu:
 * <ul>
 *   <li>hear: đọc tiếng phim trước bằng ffmpeg, cắt câu bằng Silero VAD, nghe bằng mô hình trên máy hoặc máy chủ AI,
 *       rồi dịch (Gemini, Hy-MT3, máy chủ AI) nếu chọn;</li>
 *   <li>subs: dịch phụ đề có sẵn (file bên cạnh hoặc phụ đề chữ trong phim);</li>
 *   <li>pikpak: Phụ đề AI của PikPak ({@link PikPakLive}).</li>
 * </ul>
 * PlayerM báo vị trí phát (/position) và hỏi các câu quanh vị trí đó (/cues). Câu đã nghe và đã dịch lưu ở
 * &lt;dữ liệu&gt;/cache/&lt;sha1&gt;.json để lần sau mở lại không phải nghe lại.
 */
public final class Session {

    public static final String HEAR = "hear", SUBS = "subs", PIKPAK = "pikpak";

    static final int RATE = Audio.RATE;
    private static final int PAD = RATE / 5;
    private static final int LANG_VOTES = 12, LANG_GIVE_UP = 40;

    // ---- cấu hình
    public final String id;
    final String mode, url, title, filmKey, target, asrChoice, mtChoice;
    final Map<String, Object> opts;
    private final Server srv;
    private final long lead;
    private final boolean local;
    private final File cacheFile;

    // ---- câu và phần đã nghe (khoá this)
    static final class Line {
        long start, end, added;
        String text, spoken = "", tr;
        /** Bản dịch hiện tạm (lô chưa xong): chưa lưu, lô hỏng thì bỏ. */
        boolean draft;
        /** Nghe bằng mô hình cũ, giữ để hiện tạm tới khi mô hình mới nghe tới đây (không dịch, không lưu). */
        boolean old;
        /** Số lần bộ dịch bỏ sót câu này. */
        int missed;
    }
    private final List<Line> lines = new ArrayList<>();
    private final List<long[]> done = new ArrayList<>();
    private long[] curRange;
    private boolean dirty, srtSaved;
    /** Bản .srt đã lưu: "orig" (tiếng gốc) hoặc mã tiếng đã dịch. */
    private String srtKind = "";
    private String srtPath = "";

    // ---- trạng thái
    volatile long posMs;
    private volatile boolean closed;
    private volatile String note = "", error = "", trNote = "";
    private volatile String heardLang = "auto";
    private volatile String cacheAsr = "";
    private volatile long durationMs = -1;
    long lastTouch = System.currentTimeMillis();

    // ---- đọc trước
    private Audio.Probe probe;
    private Audio.Track track;
    private Audio.Reader reader;
    private volatile long readerStart, readerAt;
    private volatile boolean readerEnded;
    private long lastHole = -1;

    // ---- nghe (luồng riêng)
    private static final class Chunk {
        final short[] pcm; final int n; final long pos; final boolean eos; final long gen;
        Chunk(short[] pcm, int n, long pos, boolean eos, long gen) { this.pcm = pcm; this.n = n; this.pos = pos; this.eos = eos; this.gen = gen; }
    }
    private final LinkedBlockingQueue<Chunk> queue = new LinkedBlockingQueue<>(150);
    private volatile long gen;
    private Thread asrThread, trThread;
    private Asr asr;
    private Asr.Cut vad;
    /** Bật "Bắt giọng nhỏ": phim tiếng Nhật thì cắt câu bằng WhisperSeg. softBad = mở không được, thôi không thử lại. */
    private boolean softBad;
    /** Mở phiên đã có câu nghe từ lần trước. */
    private boolean cached;
    /** Phần nghe trong bộ nhớ đệm cắt câu bằng gì: "" = Silero, "soft" = WhisperSeg. */
    private volatile String cacheCut = "";
    /** Số câu nghe được, và số câu có chữ kana (tiếng Nhật), cho mô hình không tự nói tiếng phim. */
    private int heardN, kanaN;
    private volatile boolean para;
    /** Mô hình chuyên đang nghe (parakeet, haas-ja, moon-ja…, hoặc gói Sơn chọn tay); null = SenseVoice. */
    private volatile String alt;
    private Asr.Denoiser denoiser;
    private long vadBase = -1, expectMs = -1;
    private final float[] win = new float[512];
    private int winLen;
    private final float[] ring = new float[RATE * 60];
    private long fed;
    private final HashMap<String, Integer> langVotes = new HashMap<>();
    private int langVoteN;

    // ---- dịch
    /** Bảng tên riêng (chỉ khi dịch sang tiếng Việt), và bảng đã dùng cho các bản dịch trong bộ nhớ đệm. */
    private final Names names;
    private Names cacheNames = Names.NONE;
    private volatile Mt mt;
    private volatile boolean trOn;
    /** Tăng khi tua ra khỏi chỗ đang dịch: lô đang dịch dở bị bỏ. */
    private volatile long trGen;
    private long trFrom = -1, trTo = -1;
    /** Từ lúc gửi tới khi có câu dịch đầu tiên, trung bình (ms); 0 = chưa đo. */
    private volatile long firstMs;

    private void firstDone(long sentAt) {
        long ms = Math.max(1, System.currentTimeMillis() - sentAt);
        firstMs = firstMs == 0 ? ms : (firstMs * 2 + ms) / 3;
    }
    /** PlayerM báo phim đang chạy (không phải tạm dừng), để nhường CPU cho phim. */
    volatile boolean playing;

    private PikPakLive live;

    @SuppressWarnings("unchecked")
    Session(Server srv, String id, Map<String, Object> o) throws IOException {
        this.srv = srv;
        this.id = id;
        this.opts = o;
        mode = Json.str(o, "mode", HEAR);
        url = Json.str(o, "url", "");
        title = Json.str(o, "title", "");
        names = "vi".equals(Json.str(o, "target", "")) ? Names.of(Json.map(o, "names")) : Names.NONE;
        filmKey = Json.str(o, "key", url.replaceAll("\\?.*$", ""));
        target = Json.str(o, "target", "");                 // "", "vi", "en"
        asrChoice = Json.str(o, "asr", "auto");             // auto | <gói> | conn:<id>
        mtChoice = Json.str(o, "translator", "gemini");     // gemini | hy-mt3 | conn:<id>
        posMs = Json.num(o, "position", 0);
        // file trên máy / ổ mạng (PlayerM báo, kể cả khi phát qua máy chủ nội bộ): đọc trước không giới hạn
        local = Json.bool(o, "localFile", !(url.startsWith("http://") || url.startsWith("https://")));
        long leadMin = Json.num(o, "leadMinutes", 15);
        lead = local ? Long.MAX_VALUE : Math.max(1, leadMin) * 60_000L;
        String which = mode + "|" + (SUBS.equals(mode) ? Json.str(o, "subSource", "") : asrChoice);
        cacheFile = new File(srv.cacheDir(), sha1(filmKey + "|" + which) + ".json");
        if (url.isEmpty()) throw new IOException("thiếu đường dẫn phim");
        // link web: header của trang (Referer, Cookie…) và HLS
        Map<String, Object> hm = Json.map(o, "headers");
        if (hm != null && !hm.isEmpty()) {
            Map<String, String> h = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, Object> e : hm.entrySet()) h.put(e.getKey(), String.valueOf(e.getValue()));
            Audio.HEADERS.put(url, h);
        }
        if (Json.bool(o, "hls", false)) Audio.HLS.add(url);
    }

    // ------------------------------------------------------------------ mở / đóng

    void start() {
        if (PIKPAK.equals(mode)) {
            live = new PikPakLive(this, opts);
            live.start();
            return;
        }
        load();
        synchronized (this) { cached = !lines.isEmpty(); }
        // Sơn vừa gạt "Bắt giọng nhỏ": nghe lại từ chỗ đang xem dù phim đã nghe xong. Chỉ mở lại phim cũ thì giữ nguyên, khỏi tốn lượt dịch
        if (HEAR.equals(mode) && cached && Json.bool(opts, "recut", false)) {
            boolean soft = Json.bool(opts, "softVoice", true) && "ja".equals(heardLang) && srv.models().ready("whisperseg");
            if (soft != "soft".equals(cacheCut)) {
                redoAhead();
                cacheCut = soft ? "soft" : "";
            }
        }
        if (!target.isEmpty()) {
            trOn = true;
            trThread = new Thread(this::trLoop, "subai-dich-" + id);
            trThread.setDaemon(true);
            trThread.start();
        }
        if (SUBS.equals(mode)) {
            Thread t = new Thread(this::loadSubs, "subai-phude-" + id);
            t.setDaemon(true);
            t.start();
            return;
        }
        asrThread = new Thread(this::asrLoop, "subai-nghe-" + id);
        asrThread.setDaemon(true);
        asrThread.start();
        Thread t = new Thread(() -> {
            try {
                probe = Audio.probe(url);
                durationMs = probe.durationMs;
                track = Audio.pick(probe, Json.str(opts, "audioLang", ""), (int) Json.num(opts, "audioIndex", -1));
                if (track == null) { fail("phim không có tiếng"); return; }
                startReader(posMs);
            } catch (IOException e) {
                fail("không đọc được tiếng phim: " + e.getMessage());
            }
        }, "subai-mo-" + id);
        t.setDaemon(true);
        t.start();
    }

    void close() {
        if (closed) return;
        closed = true;
        if (live != null) live.close();
        if (reader != null) reader.stop();
        queue.clear();
        queue.offer(new Chunk(null, 0, 0, true, -1));
        if (asrThread != null) asrThread.interrupt();
        if (trThread != null) trThread.interrupt();
        synchronized (this) { notifyAll(); }
        if (mt != null) mt.close();
        Thread s = new Thread(this::save, "subai-luu");
        s.start();
    }

    boolean closed() { return closed; }

    private void fail(String m) {
        error = m;
        Log.w("phiên " + id + ": " + m);
    }

    void note(String m) {
        note = m;
        Log.i("phiên " + id + ": " + m);
    }

    // ------------------------------------------------------------------ vị trí phát

    /** PlayerM báo vị trí; seek = vừa tua. */
    void position(long ms, boolean seek) {
        posMs = ms;
        lastTouch = System.currentTimeMillis();
        synchronized (this) { notifyAll(); }
        if (live != null) { live.position(ms, seek); return; }
        if (seek && trOn) dropBatchIfFar(ms);
        if (!seek || closed || !HEAR.equals(mode) || track == null) return;
        // đang đọc đúng đoạn đó thì để yên; chưa nghe chỗ đó thì đọc lại từ đó (giữ phần đã nghe)
        boolean covered = isDone(ms) && readerAt >= ms;
        boolean readingIt = ms >= readerStart && ms <= readerAt + 5000;
        if (!covered && !readingIt) startReader(ms);
    }

    /**
     * Vừa tua: lô đang dịch không có câu nào quanh chỗ mới, mà chỗ mới còn câu chưa dịch (hay chưa nghe) thì bỏ lô
     * đó để dịch ngay chỗ đang xem. Tua lại chỗ đã dịch rồi thì để yên.
     */
    private synchronized void dropBatchIfFar(long ms) {
        if (trFrom < 0 || (trTo >= ms && trFrom <= ms + 20_000)) return;
        boolean need = heardTo(ms) < ms + 30_000;
        for (int i = 0; i < lines.size() && !need; i++) {
            Line l = lines.get(i);
            if (l.start > ms + 60_000) break;
            need = l.tr == null && !l.old && l.end >= ms - 3000;
        }
        if (need) trGen++;
    }

    // ------------------------------------------------------------------ đọc trước

    private synchronized void startReader(long fromMs) {
        if (closed) return;
        if (reader != null) reader.stop();
        long g = ++gen;
        queue.clear();
        readerStart = fromMs;
        readerAt = fromMs;
        readerEnded = false;
        long skip = doneEnd(fromMs);
        long from = skip > fromMs ? skip : fromMs;
        try {
            reader = new Audio.Reader(url, from, track, new Audio.Sink() {
                @Override public void chunk(short[] pcm, int n, long pos) throws InterruptedException {
                    if (closed || g != gen) throw new InterruptedException();
                    readerAt = pos;
                    while (!closed && g == gen && pos - posMs > leadNow()) Thread.sleep(300);
                    if (isDone(pos)) {
                        long end = doneEnd(pos);
                        // phần này đã nghe: nhảy qua khi còn dài
                        if (end > pos + 30_000) { jump(end, g); throw new InterruptedException(); }
                        return;
                    }
                    while (!closed && g == gen && !queue.offer(new Chunk(pcm, n, pos, false, g), 300, TimeUnit.MILLISECONDS)) { }
                }

                @Override public void end(boolean complete) {
                    if (closed || g != gen) return;
                    if (complete) readerEnded = true;
                    queue.offer(new Chunk(null, 0, 0, true, g));
                }
            });
        } catch (IOException e) {
            fail("không chạy được ffmpeg: " + e.getMessage());
        }
    }

    /**
     * Đọc trước bao xa. Hy-MT3 chạy bằng CPU thì nghe chỉ đi trước 3 phút, để CPU dành cho dịch (nghe cả phim cùng
     * lúc làm Hy-MT3 trên CPU chậm hẳn: ~2 chữ/giây).
     */
    private long leadNow() {
        if (trOn && mt instanceof HyMt && HyMt.onCpu()) return Math.min(lead, 180_000);
        return lead;
    }

    private void jump(long to, long g) {
        Thread t = new Thread(() -> { synchronized (Session.this) { if (g == gen && !closed) startReader(to); } });
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ nghe

    private void asrLoop() {
        long lastSave = System.currentTimeMillis();
        try {
            while (!closed) {
                Chunk c = queue.poll(500, TimeUnit.MILLISECONDS);
                if (c == null) continue;
                if (c.gen != gen && c.gen != -1) continue;
                if (c.eos) {
                    if (closed) break;
                    endOfSound();
                    continue;
                }
                if (!ensureModel()) { queue.clear(); continue; }
                take(c);
                if (softDue()) toSoft();
                if (System.currentTimeMillis() - lastSave > 30_000) {
                    lastSave = System.currentTimeMillis();
                    save();
                }
            }
        } catch (InterruptedException ignored) {
        } finally {
            if (vad != null) vad.release();
            if (asr != null) asr.release();
            if (denoiser != null) denoiser.release();
            denoiser = null;
            vad = null;
            asr = null;
        }
    }

    private boolean ensureModel() {
        if (asr != null) return true;
        if (!error.isEmpty()) return false;
        try {
            Models m = srv.models();
            if (asrChoice.startsWith("conn:")) {
                OpenAi.Conn c = srv.conn(asrChoice.substring(5));
                if (c == null) throw new IOException("không còn kết nối " + asrChoice.substring(5));
                String l = Langs.iso2(track == null ? "" : track.lang);
                asr = new Asr.Remote(c, l);
            } else {
                String base = "auto".equals(asrChoice) ? "sensevoice" : asrChoice;
                Models.Pack p = m.get(base);
                if (p == null || !"asr".equals(p.kind)) throw new IOException("không có gói mô hình nghe " + base);
                if (!m.ready(p.id)) throw new IOException("chưa tải mô hình " + p.title);
                if ("auto".equals(asrChoice)) {
                    // track nói tiếng châu Âu SenseVoice không biết (Pháp, Đức…): đó là tiếng phim, Parakeet nghe
                    String tl = Langs.iso2(track == null ? "" : track.lang + " " + track.title);
                    if ("auto".equals(heardLang) && Langs.PK.contains(tl) && !Langs.SV.contains(tl) && m.ready("parakeet"))
                        heardLang = tl;
                }
                String sp = "auto".equals(asrChoice) ? specialistFor(heardLang) : null;
                if (sp != null) {
                    asr = new Asr.Sherpa(m, m.get(sp), heardLang);
                    alt = sp;
                    para = "parakeet".equals(sp);
                    if (!sp.startsWith("moon-") && !sp.equals(cacheAsr)) redoAhead();
                    cacheAsr = sp;
                } else if (!"auto".equals(asrChoice)) {
                    // Sơn chọn tay một mô hình (Parakeet, Haas-ja, Qwen3-ASR…): dùng cho cả phim
                    String known = Langs.SV.contains(heardLang) ? heardLang : "auto";
                    if ("cohere".equals(p.engine)) {
                        // Cohere Nano nghe chắc hơn khi biết trước tiếng: lấy từ lần nghe trước, hoặc nhãn bản tiếng
                        String tl = Langs.NANO.contains(heardLang) ? heardLang : Langs.iso2(track == null ? "" : track.lang + " " + track.title);
                        known = Langs.NANO.contains(tl) ? tl : "auto";
                        if (!"auto".equals(known)) heardLang = known;
                    }
                    asr = new Asr.Sherpa(m, p, known);
                    alt = p.id;
                    para = "parakeet".equals(p.id);
                    cacheAsr = p.id;
                } else {
                    asr = new Asr.Sherpa(m, p, Langs.SV.contains(heardLang) ? heardLang : "auto");
                }
                if (asr.fixedLang() != null) heardLang = asr.fixedLang();
            }
            Models.Pack v = m.get("silero-vad");
            if (v == null || !m.ready(v.id)) throw new IOException("chưa tải Silero VAD");
            vad = new Asr.Cutter(m.file(v, "silero_vad.onnx"));
            if (softDue()) toSoft();
            Models.Pack dn = m.get("denoise");
            if (Json.bool(opts, "denoise", true) && dn != null && m.ready(dn.id) && denoiser == null) {
                try { denoiser = new Asr.Denoiser(m.file(dn, dn.param("model"))); }
                catch (Throwable e) { Log.w("DPDFNet: " + e.getMessage()); }
            }
            return true;
        } catch (Throwable e) {
            fail("không mở được mô hình nghe: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
            return false;
        }
    }

    /**
     * Mô hình chuyên cho tiếng [l] khi đã tải (theo readerPM): Parakeet cho tiếng Anh và châu Âu, Haas-ja cho tiếng
     * Nhật, Moonshine cho Nhật/Hàn/Trung/Việt khi xem trực tiếp (PikPak, phim mạng: không kịp nghe trước).
     */
    private String specialistFor(String l) {
        Models m = srv.models();
        if (l == null || "auto".equals(l)) return null;
        if (Langs.PK.contains(l) && m.ready("parakeet")) return "parakeet";
        if ("ja".equals(l) && m.ready("haas-ja")) return "haas-ja";
        if (!local && java.util.Arrays.asList("ja", "ko", "zh", "vi").contains(l) && m.ready("moon-" + l)) return "moon-" + l;
        return null;
    }

    /** Mô hình chuyên thay SenseVoice; Parakeet và Haas-ja nghe lại phần trước hình đã nghe bằng SenseVoice. */
    private void toSpecialist(String id, String l) throws IOException {
        Models.Pack p = srv.models().get(id);
        Asr held = new Asr.Sherpa(srv.models(), p, l);
        Asr old = asr;
        asr = held;
        alt = id;
        para = "parakeet".equals(id);
        if (old != null) old.release();
        if (!id.startsWith("moon-")) redoAhead();
        cacheAsr = id;
    }

    /** Phim tiếng Nhật, đang bật "Bắt giọng nhỏ" và đã tải WhisperSeg, mà còn cắt câu bằng Silero. */
    private boolean softDue() {
        if (softBad || vad == null || vad instanceof WhisperSeg || !Json.bool(opts, "softVoice", true)) return false;
        boolean ja = "ja".equals(heardLang) || (!"auto".equals(asrChoice) && "auto".equals(heardLang) && kanaN >= 3 && kanaN * 2 > heardN);
        return ja && srv.models().ready("whisperseg");
    }

    /** Đổi sang WhisperSeg và nghe lại từ vị trí hình. Chỉ gọi giữa hai mẩu tiếng: giờ của câu tính theo số mẫu bộ dò đã nhận. */
    private void toSoft() {
        Asr.Cut c;
        try {
            Models m = srv.models();
            Models.Pack p = m.get("whisperseg");
            c = new WhisperSeg(m.file(p, p.param("model")));
        } catch (Throwable e) {
            softBad = true;
            Log.w("WhisperSeg: " + e.getMessage());
            note("Không mở được WhisperSeg, cắt câu như thường: " + e.getMessage());
            return;
        }
        vad.release();
        vad = c;
        vadBase = -1;
        expectMs = -1;
        winLen = 0;
        fed = 0;
        if (!cached && !"soft".equals(cacheCut)) redoAhead();
        cacheCut = "soft";
        Log.i("phiên " + id + ": cắt câu bằng WhisperSeg");
    }

    /** Bỏ những gì đã nghe từ vị trí hình trở đi và đọc lại từ đó. */
    private void redoAhead() {
        final long from = posMs;
        synchronized (this) {
            srtSaved = false;
            // câu cũ giữ lại để hiện tạm; mô hình mới nghe tới đâu thì thay tới đó (dropOld)
            for (Line l : lines) if (l.start >= from) l.old = true;
            trGen++; // lô đang dịch là câu cũ
            List<long[]> keep = new ArrayList<>();
            for (long[] d : done) {
                if (d[0] >= from) continue;
                keep.add(new long[]{d[0], Math.min(d[1], from)});
            }
            done.clear();
            done.addAll(keep);
            curRange = null;
            dirty = true;
        }
        if (track != null) {
            Thread t = new Thread(() -> { if (!closed) startReader(from); });
            t.setDaemon(true);
            t.start();
        }
    }

    /**
     * SenseVoice nghe nhạc nền ra "The.", "I." (gắn tiếng Anh) hay một chữ Hán gắn tiếng Anh: không phải lời nói, bỏ (HANDOFF
     * mục 51). "Yeah.", "Okay." thì để, có thể là lời thật.
     */
    static boolean musicNoise(String text, String lang) {
        String w = text.replaceAll("[\\p{Punct}\\s。，、！？…]+", " ").trim().toLowerCase(java.util.Locale.ROOT);
        if (w.equals("the") || w.equals("i") || w.equals("a")) return true;
        return "en".equals(lang) && !w.isEmpty() && w.codePointCount(0, w.length()) <= 2 && w.codePoints().allMatch(Character::isIdeographic);
    }

    /** Đủ chữ để tin tiếng mô hình đoán: từ hai từ trở lên, hoặc từ ba chữ Nhật, Trung, Hàn. Một từ lẻ hay là nhạc. */
    static boolean tellsMuch(String text) {
        String w = text.replaceAll("[\\p{Punct}\\s。，、！？…]+", " ").trim();
        int cjk = 0;
        for (int i = 0; i < w.length(); i++) if (w.charAt(i) >= 0x2E80) cjk++;
        return cjk >= 3 || (cjk == 0 && w.indexOf(' ') > 0);
    }

    /** Câu ngắn hay bị đoán nhầm tiếng: khi các câu dài đầu tiên phần lớn cùng một tiếng, giữ tiếng đó cho cả phim. */
    private void voteLang(String spoken, int samples, String text) {
        if (!"auto".equals(asrChoice) || !"auto".equals(heardLang) || langVoteN >= LANG_GIVE_UP) return;
        if (samples < RATE || text == null || !tellsMuch(text)) return;
        String l = spoken == null ? "" : spoken;
        if (!Langs.SV.contains(l)) return;
        langVotes.merge(l, 1, Integer::sum);
        langVoteN++;
        if (langVoteN < LANG_VOTES) return;
        String top = null;
        int best = 0;
        for (Map.Entry<String, Integer> e : langVotes.entrySet()) if (e.getValue() > best) { best = e.getValue(); top = e.getKey(); }
        if (top == null || best * 4 < langVoteN * 3) return;
        String sp = specialistFor(top);
        if (sp != null) {
            try {
                heardLang = top;
                toSpecialist(sp, top);
                note("Phim nói " + Langs.name(top) + ", chuyển sang " + srv.models().get(sp).title);
                synchronized (this) { dirty = true; }
                return;
            } catch (Throwable e) {
                para = false;
                alt = null;
            }
        }
        try {
            Asr held = new Asr.Sherpa(srv.models(), srv.models().get("sensevoice"), top);
            Asr old = asr;
            asr = held;
            heardLang = top;
            synchronized (this) { dirty = true; }
            if (old != null) old.release();
        } catch (Throwable e) {
            langVoteN = LANG_GIVE_UP;
        }
    }

    private void take(Chunk c) {
        if (expectMs >= 0 && Math.abs(c.pos - expectMs) > 400) {
            finishSegments();
            endRange();
        }
        if (vadBase < 0) {
            vadBase = c.pos;
            winLen = 0;
            fed = 0;
            synchronized (this) { curRange = new long[]{c.pos, c.pos}; }
        }
        for (int i = 0; i < c.n; i++) {
            win[winLen++] = c.pcm[i] / 32768f;
            if (winLen == win.length) {
                for (float v : win) ring[(int) (fed++ % ring.length)] = v;
                vad.accept(win.clone());
                winLen = 0;
                drain();
            }
        }
        expectMs = c.pos + c.n * 1000L / RATE;
        // WhisperSeg quyết theo từng cửa sổ 30 giây: chỉ tính là đã nghe tới chỗ nó quyết xong
        long settled = vad.settled();
        synchronized (this) { if (curRange != null) curRange[1] = settled < 0 ? expectMs : Math.max(curRange[1], vadBase + settled * 1000L / RATE); }
    }

    private void endOfSound() {
        finishSegments();
        endRange();
        maybeSrt();
        // đọc từ giữa phim (file trên máy): quay lại nghe phần trước để có cả phim
        if (readerEnded && !closed && lead == Long.MAX_VALUE) {
            long hole = firstHole(durationMs);
            if (hole >= 0 && hole != lastHole) {
                lastHole = hole;
                startReader(hole);
            }
        }
    }

    private synchronized long firstHole(long duration) {
        long at = 0;
        for (long[] d : done) {
            if (d[0] > at + 2000) return at;
            at = Math.max(at, d[1]);
        }
        return duration > 0 && at < duration - 3000 ? at : -1;
    }

    private void finishSegments() {
        if (vad == null) return;
        if (vadBase >= 0) {
            vad.flush();
            drain();
            vad.reset();
            synchronized (this) { if (curRange != null && expectMs > curRange[1]) curRange[1] = expectMs; }
        }
        vadBase = -1;
        expectMs = -1;
        winLen = 0;
        fed = 0;
    }

    private synchronized void endRange() {
        if (curRange != null && curRange[1] - curRange[0] > 1000) addDone(curRange);
        if (curRange != null) {
            long[] r = curRange;
            lines.removeIf(l -> l.old && l.start >= r[0] && l.start < r[1]); // mô hình mới nghe chỗ này không có tiếng nói
        }
        curRange = null;
        dirty = true;
    }

    private void drain() {
        while (!vad.empty()) {
            SpeechSegment s = vad.front();
            vad.pop();
            float[] smp = s.getSamples();
            if (smp == null || smp.length < RATE / 5) continue;
            long st = vadBase + s.getStart() * 1000L / RATE;
            long en = st + smp.length * 1000L / RATE;
            try {
                long t0 = System.currentTimeMillis();
                // WhisperSeg đã chừa đầu đuôi; đệm thêm là lấn sang câu bên cạnh, chữ bị nghe hai lần
                float[] x = vad instanceof WhisperSeg ? smp : padded(s.getStart(), smp);
                // giờ của chữ tính từ đầu x: x dài hơn smp thì có phần đệm phía trước
                long x0 = x == smp ? st : vadBase + Math.max(0, s.getStart() - PAD) * 1000L / RATE;
                if (denoiser != null) x = denoiser.clean(x);
                Asr.Heard h = asr.hear(x);
                String held = asr.heldLang();
                if (held != null && !held.equals(heardLang)) { heardLang = held; dirty = true; }
                String sp = alt != null && !alt.equals("qwen3-asr") && !alt.equals("cohere-nano") ? heardLang : h.lang;
                dropOld(en);
                if (!asr.tellsLang() || h.text == null || !musicNoise(h.text, h.lang)) addLines(h.text, sp, st, en, h, x0);
                rest(st, System.currentTimeMillis() - t0);
                if (asr.tellsLang()) voteLang(h.lang, smp.length, h.text);
            } catch (IOException e) {
                trNote = e.getMessage();
                Log.w("nghe lỗi: " + e.getMessage());
            }
        }
    }

    /** Mô hình mới đã nghe tới [ms]: bỏ các câu của mô hình cũ trước đó. */
    private synchronized void dropOld(long ms) {
        lines.removeIf(l -> l.old && l.start < ms);
    }

    /**
     * Nhường CPU cho phim: phim đang chạy mà đã nghe trước hơn 5 phút thì nghỉ một quãng bằng lúc vừa làm
     * (nửa sức). Tạm dừng phim, hay chưa nghe đủ xa, thì chạy hết sức.
     */
    private void rest(long at, long worked) {
        if (!playing || at - posMs < 300_000 || worked <= 0) return;
        long g = gen;
        long until = System.currentTimeMillis() + Math.min(3000, worked);
        try {
            while (!closed && g == gen && playing && System.currentTimeMillis() < until) Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private float[] padded(long start, float[] smp) {
        long from = Math.max(0, start - PAD), to = Math.min(fed, start + smp.length + PAD);
        if (from < fed - ring.length || to - from <= smp.length || to - from > ring.length) return smp;
        float[] out = new float[(int) (to - from)];
        for (int i = 0; i < out.length; i++) out[i] = ring[(int) ((from + i) % ring.length)];
        return out;
    }

    void addLines(String text, String spoken, long s, long e) { addLines(text, spoken, s, e, null, 0); }

    /** [h], [x0]: giờ từng chữ của mô hình và mốc 0 của nó trên phim; không có thì chia giờ theo số chữ. */
    void addLines(String text, String spoken, long s, long e, Asr.Heard h, long x0) {
        if (text == null) return;
        String t = Repeats.tidy(text.trim());
        boolean any = false;
        for (int i = 0; i < t.length() && !any; i++) any = Character.isLetterOrDigit(t.charAt(i));
        if (!any) return;
        heardN++;
        if (t.codePoints().anyMatch(c -> c >= 0x3041 && c <= 0x30FA)) kanaN++;
        String sp = spoken == null ? "" : spoken;
        List<String> parts = split(t);
        long[][] at = times(parts, s, e, h, x0);
        synchronized (this) {
            for (int i = 0; i < parts.size(); i++) {
                Line l = new Line();
                l.start = at[i][0];
                l.end = at[i][1];
                l.text = parts.get(i);
                l.spoken = sp;
                l.added = System.currentTimeMillis();
                insert(l);
            }
            dirty = true;
            notifyAll();
        }
    }

    /** Giờ bắt đầu / kết thúc của từng phần trong đoạn [s, e]. */
    static long[][] times(List<String> parts, long s, long e, Asr.Heard h, long x0) {
        int n = parts.size();
        long[][] out = new long[n][];
        long[] first = n > 1 && h != null && h.times != null ? spokenAt(parts, h, x0) : null;
        if (first != null) {
            // first[2i], first[2i+1] = lúc nói chữ đầu và chữ cuối của phần i
            long[] st = new long[n];
            for (int i = 0; i < n; i++) st[i] = i == 0 ? s : Math.min(e, Math.max(st[i - 1] + 200, first[2 * i]));
            for (int i = 0; i < n; i++) {
                long next = i == n - 1 ? e : st[i + 1];
                // im lặng dài giữa hai câu: tắt câu trước sau chữ cuối 1,2 giây, không giữ tới câu sau
                out[i] = new long[]{st[i], i == n - 1 ? Math.max(e, st[i] + 200) : Math.min(next, Math.max(st[i] + 200, first[2 * i + 1] + 1200))};
            }
            return out;
        }
        int total = 0;
        for (String p : parts) total += p.length();
        long at = s;
        for (int i = 0; i < n; i++) {
            long end = i == n - 1 ? e : at + (e - s) * parts.get(i).length() / Math.max(1, total);
            out[i] = new long[]{at, end};
            at = end;
        }
        return out;
    }

    /** Khớp chữ của từng phần với giờ mô hình cho, đếm theo chữ cái/chữ số (dấu câu, khoảng trắng có thể khác). */
    private static long[] spokenAt(List<String> parts, Asr.Heard h, long x0) {
        int all = 0;
        for (String p : parts) all += letters(p);
        int tok = 0;
        for (String k : h.tokens) tok += letters(k);
        if (all == 0 || tok != all) return null;
        long[] when = new long[all];
        int c = 0;
        long prev = Long.MIN_VALUE;
        for (int i = 0; i < h.tokens.length; i++) {
            long ms = x0 + Math.round(h.times[i] * 1000.0);
            if (ms < prev) return null; // giờ chạy lùi: không tin được
            prev = ms;
            for (int k = letters(h.tokens[i]); k > 0; k--) when[c++] = ms;
        }
        long[] out = new long[parts.size() * 2];
        c = 0;
        for (int i = 0; i < parts.size(); i++) {
            int m = letters(parts.get(i));
            if (m == 0) return null;
            out[2 * i] = when[c];
            c += m;
            out[2 * i + 1] = when[c - 1];
        }
        return out;
    }

    private static int letters(String s) {
        int n = 0;
        if (s != null) for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) n++;
        return n;
    }

    /** Câu dài cắt ở dấu câu cho dễ đọc. */
    static List<String> split(String t) {
        List<String> out = new ArrayList<>();
        boolean cjk = false;
        for (int i = 0; i < t.length() && !cjk; i++) {
            Character.UnicodeScript u = Character.UnicodeScript.of(t.charAt(i));
            cjk = u == Character.UnicodeScript.HAN || u == Character.UnicodeScript.HIRAGANA
                    || u == Character.UnicodeScript.KATAKANA || u == Character.UnicodeScript.HANGUL;
        }
        int max = cjk ? 24 : 46, min = cjk ? 8 : 16;
        if (t.length() <= max) { out.add(t); return out; }
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            cur.append(ch);
            boolean punct = "。！？!?.,，、;；".indexOf(ch) >= 0;
            boolean space = !cjk && ch == ' ' && cur.length() >= max;
            if ((punct && cur.length() >= min) || space || (cjk && cur.length() >= max + 6)) {
                out.add(cur.toString().trim());
                cur.setLength(0);
            }
        }
        if (cur.toString().trim().length() > 0) {
            if (!out.isEmpty() && cur.toString().trim().length() < min / 2) {
                String last = out.remove(out.size() - 1);
                out.add((last + (cjk ? "" : " ") + cur.toString().trim()).trim());
            } else out.add(cur.toString().trim());
        }
        return out;
    }

    // ------------------------------------------------------------------ câu và phần đã nghe (khoá this)

    private void insert(Line l) {
        int i = lines.size();
        while (i > 0 && lines.get(i - 1).start > l.start) i--;
        // câu của mô hình cũ chạm vào câu mới thì bỏ hẳn
        while (i > 0 && lines.get(i - 1).old && lines.get(i - 1).end > l.start) lines.remove(--i);
        while (i < lines.size() && lines.get(i).old && lines.get(i).start < l.end) lines.remove(i);
        if (i > 0 && overlap(lines.get(i - 1), l)) lines.remove(--i);
        if (i < lines.size() && overlap(lines.get(i), l)) lines.remove(i);
        lines.add(i, l);
    }

    private static boolean overlap(Line a, Line b) {
        long o = Math.min(a.end, b.end) - Math.max(a.start, b.start);
        return o > 0 && o > (Math.min(a.end - a.start, b.end - b.start)) / 2;
    }

    private void addDone(long[] r) {
        long[] n = {r[0], r[1]};
        List<long[]> out = new ArrayList<>();
        for (long[] d : done) {
            if (d[1] < n[0] - 500 || d[0] > n[1] + 500) out.add(d);
            else { n[0] = Math.min(n[0], d[0]); n[1] = Math.max(n[1], d[1]); }
        }
        out.add(n);
        out.sort((a, b) -> Long.compare(a[0], b[0]));
        done.clear();
        done.addAll(out);
    }

    private synchronized boolean isDone(long ms) {
        for (long[] d : done) if (d[0] <= ms && ms + 200 <= d[1]) return true;
        return false;
    }

    private synchronized long doneEnd(long ms) {
        for (long[] d : done) if (d[0] <= ms && ms < d[1]) return d[1];
        return -1;
    }

    /** Đã nghe tới đâu kể từ [ms] (gồm đoạn đang nghe); -1 khi chỗ đó chưa nghe. */
    synchronized long heardTo(long ms) {
        long best = -1;
        for (long[] d : done) if (d[0] <= ms + 500 && ms < d[1]) best = Math.max(best, d[1]);
        if (curRange != null && curRange[0] <= ms + 500 && ms < curRange[1]) best = Math.max(best, curRange[1]);
        if (best >= 0 && best >= durationMs - 1500 && durationMs > 0) best = Long.MAX_VALUE;
        return best;
    }

    // ------------------------------------------------------------------ dịch phụ đề có sẵn

    private void loadSubs() {
        try {
            String src = Json.str(opts, "subSource", "");
            List<SubFile.Cue> cues = src.startsWith("embedded:")
                    ? SubFile.extract(url, Integer.parseInt(src.substring(9)))
                    : SubFile.load(src);
            if (cues.isEmpty()) { fail("phụ đề không có câu nào"); return; }
            synchronized (this) {
                // giữ bản dịch đã lưu nếu câu khớp
                Map<String, String> had = new HashMap<>();
                for (Line l : lines) if (l.tr != null) had.put(l.start + "|" + l.text, l.tr);
                lines.clear();
                for (SubFile.Cue c : cues) {
                    Line l = new Line();
                    l.start = c.start;
                    l.end = c.end;
                    l.text = c.text;
                    l.tr = had.get(c.start + "|" + c.text);
                    lines.add(l);
                }
                done.clear();
                long end = cues.get(cues.size() - 1).end;
                done.add(new long[]{0, end});
                durationMs = end;
                readerEnded = true;
                dirty = true;
                notifyAll();
            }
            note("Dịch phụ đề có sẵn · " + cues.size() + " câu");
        } catch (Exception e) {
            fail("không đọc được phụ đề: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ dịch

    private Mt makeMt() throws IOException {
        if (mtChoice.startsWith("conn:")) {
            OpenAi.Conn c = srv.conn(mtChoice.substring(5));
            if (c == null) throw new Mt.Fatal("không còn kết nối " + mtChoice.substring(5));
            return new OpenAi.Translator(c);
        }
        if ("gemini".equals(mtChoice)) return new Gemini(Json.str(opts, "geminiKey", ""));
        if ("groq".equals(mtChoice)) return new Groq(Json.str(opts, "groqKey", ""), Json.str(opts, "groqModel", ""));
        Models.Pack p = srv.models().get(mtChoice);
        if (p == null || !"mt".equals(p.kind)) throw new Mt.Fatal("không có bộ dịch " + mtChoice);
        if (!srv.models().ready(p.id)) throw new Mt.Fatal("chưa tải " + p.title);
        if (!"llama".equals(p.engine)) throw new Mt.Fatal("chưa biết kiểu bộ dịch " + p.engine);
        // gpuMode: auto | on | off (bản cũ gửi "gpu": true/false)
        String gm = Json.str(opts, "gpuMode", Json.bool(opts, "gpu", true) ? "auto" : "off");
        Models.Pack cuda = srv.models().get("llama-cuda");
        File cudaDir = cuda != null && srv.models().ready(cuda.id) ? srv.models().dir(cuda) : null;
        return new HyMt(srv.models().file(p, p.param("model")), gm, cudaDir, Json.str(opts, "gpuCard", "auto"));
    }

    private void trLoop() {
        try {
            mt = makeMt();
            mt.names(names);
        } catch (IOException e) {
            if (toHyMt(e.getMessage())) { trLoopRun(); return; }
            trOn = false;
            trNote = e.getMessage() + ", hiện tiếng gốc";
            note("Không dịch được: " + e.getMessage() + " · phụ đề hiện tiếng gốc");
            return;
        }
        warmMt();
        trLoopRun();
    }

    /** Mở mô hình dịch ngay, trong lúc bộ nghe còn đang mở. Phim đã dịch xong từ trước thì khỏi mở. */
    private void warmMt() {
        synchronized (this) {
            boolean all = !lines.isEmpty() && heardTo(0) == Long.MAX_VALUE;
            for (Line l : lines) if (l.tr == null) { all = false; break; }
            if (all) return;
        }
        try {
            mt.warm();
        } catch (IOException e) {
            Log.w("mở trước bộ dịch: " + e.getMessage()); // câu đầu tiên sẽ thử lại và báo đúng cách
        }
    }

    private void trLoopRun() {
        int fails = 0;
        while (!closed && trOn) {
            List<Line> batch = new ArrayList<>();
            List<Mt.Item> context = new ArrayList<>();
            final long g;
            synchronized (this) {
                g = trGen;
                pick(batch, context);
                if (batch.isEmpty()) {
                    try { wait(700); } catch (InterruptedException e) { return; }
                    continue;
                }
                trFrom = batch.get(0).start;
                trTo = batch.get(batch.size() - 1).end;
            }
            List<String> texts = new ArrayList<>(), spoken = new ArrayList<>();
            for (Line l : batch) { texts.add(l.text); spoken.add(l.spoken); }
            final long sent = System.currentTimeMillis();
            final boolean[] got = {false};
            try {
                String[] out = mt.translate(context, texts, spoken, target, () -> closed || g != trGen, (i, tr) -> {
                    if (!got[0]) { got[0] = true; firstDone(sent); }
                    synchronized (Session.this) {
                        Line l = batch.get(i);
                        l.tr = tr;
                        l.draft = true;
                    }
                });
                if (!got[0]) firstDone(sent);
                synchronized (this) {
                    for (int i = 0; i < batch.size(); i++) {
                        Line l = batch.get(i);
                        // bộ dịch bỏ sót: hỏi lại ở lô sau, ba lần vẫn không có thì thôi (hiện tiếng gốc)
                        l.tr = out[i] != null ? out[i] : ++l.missed >= 3 ? "" : null;
                        l.draft = false;
                    }
                    dirty = true;
                }
                fails = 0;
                trNote = "";
                maybeSrt();
            } catch (Mt.Fatal e) {
                if (closed) return;
                if (toHyMt(e.getMessage())) continue;
                trOn = false;
                trNote = e.getMessage() + ", hiện tiếng gốc";
                note("Không dịch được: " + e.getMessage() + " · phụ đề hiện tiếng gốc");
                return;
            } catch (Mt.Refused e) {
                if (closed) return;
                if ((e.daily || e.badKey) && toHyMt(e.getMessage())) continue;
                if (e.daily || e.badKey) {
                    trOn = false;
                    trNote = e.daily ? "hết lượt " + (mt == null ? "" : mt.name() + " ") + "hôm nay, hiện tiếng gốc" : e.getMessage();
                    note(e.getMessage() + " · phụ đề hiện tiếng gốc");
                    return;
                }
                trNote = e.getMessage();
                sleep(Math.max(5000, e.retryMs));
            } catch (Net.Stopped e) {
                if (e.done != null) synchronized (this) {
                    for (int i = 0; i < batch.size() && i < e.done.length; i++) if (e.done[i] != null) {
                        batch.get(i).tr = e.done[i];
                        batch.get(i).draft = false;
                        dirty = true;
                    }
                }
                if (closed) { if (e.done != null) save(); return; }
                // tua: vòng sau dịch chỗ đang xem
            } catch (Exception e) {
                if (closed) return;
                fails++;
                trNote = e.getMessage() != null ? e.getMessage() : "lỗi mạng";
                if (fails == 3) note("Chưa dịch được: " + trNote);
                sleep(Math.min(60_000, 5000L * fails));
            } finally {
                synchronized (this) {
                    trFrom = trTo = -1;
                    // lô bỏ dở hay hỏng: bản dịch tạm chưa chắc đúng câu, bỏ để dịch lại
                    for (Line l : batch) if (l.draft) { l.draft = false; l.tr = null; }
                }
            }
        }
    }

    /** Bộ dịch đã thử mà không dùng được trong phiên này. */
    private final java.util.Set<String> mtTried = new java.util.HashSet<>();

    private static String mtId(Mt m) {
        return m instanceof Gemini ? "gemini" : m instanceof Groq ? "groq" : m instanceof HyMt ? "hy-mt3" : "khác";
    }

    /**
     * Bộ dịch đang chọn không dùng được (chưa có khoá, hết lượt hôm nay, máy chủ AI lỗi): chuyển sang bộ kế
     * (như readerPM): Gemini ↔ Groq khi có khoá, rồi Hy-MT3 trên máy khi đã tải. Báo cho Sơn biết.
     */
    private boolean toHyMt(String why) {
        if (mt != null) mtTried.add(mtId(mt));
        Mt next = null;
        String gk = Json.str(opts, "geminiKey", ""), qk = Json.str(opts, "groqKey", "");
        if (!mtTried.contains("groq") && !qk.isEmpty() && !Groq.outToday()) next = new Groq(qk, Json.str(opts, "groqModel", ""));
        else if (!mtTried.contains("gemini") && !gk.isEmpty()) next = new Gemini(gk);
        else if (!mtTried.contains("hy-mt3")) {
            Models.Pack p = srv.models().get("hy-mt3");
            if (p != null && srv.models().ready(p.id)) {
                try {
                    String gm = Json.str(opts, "gpuMode", Json.bool(opts, "gpu", true) ? "auto" : "off");
                    Models.Pack cuda = srv.models().get("llama-cuda");
                    File cudaDir = cuda != null && srv.models().ready(cuda.id) ? srv.models().dir(cuda) : null;
                    next = new HyMt(srv.models().file(p, p.param("model")), gm, cudaDir, Json.str(opts, "gpuCard", "auto"));
                } catch (Exception e) {
                    next = null;
                }
            }
        }
        if (next == null) return false;
        Mt old = mt;
        next.names(names);
        mt = next;
        if (old != null) old.close();
        trNote = "";
        note(why + " · dịch bằng " + next.name());
        return true;
    }

    /** Chọn các câu dịch tiếp; rỗng khi nên chờ. Giữ khoá. */
    private void pick(List<Line> batch, List<Mt.Item> context) {
        Mt m = mt;
        if (m == null) return;
        int size = m.batch();
        long p = posMs, now = System.currentTimeMillis();
        long limit = m.aheadLimitMs() == Long.MAX_VALUE ? Long.MAX_VALUE : p + m.aheadLimitMs();
        int first = -1;
        // phim đang chạy: câu sẽ trôi qua trước khi dịch xong thì để sau, dịch câu còn kịp hiện (không đuổi theo mãi)
        long from = playing && firstMs > 0 ? p + Math.min(15_000, firstMs + Math.min(1000, firstMs / 2)) : p - 3000;
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            if (l.start > limit) break;
            if (l.tr == null && !l.old && l.end >= from) { first = i; break; }
        }
        if (first < 0) for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            if (l.start > limit) break;
            if (l.tr == null && !l.old) { first = i; break; }
        }
        if (first < 0) return;
        Line f = lines.get(first);
        // hình đang chờ câu này (mới bật, vừa tua): lô nhỏ cho xong sớm, lô sau lại đủ cỡ
        if (f.start < p + 10_000 && f.end >= p - 3000) size = Math.min(size, m.urgentBatch());
        int waiting = 0;
        boolean capped = false;
        for (int i = first; i < lines.size() && waiting < size; i++) {
            Line l = lines.get(i);
            if (l.start > limit) { capped = true; break; }
            if (l.tr == null && !l.old) waiting++;
        }
        boolean soundDone = readerEnded && queue.isEmpty();
        // đã dịch trước gần hết mức cho phép: gom đủ lô rồi mới dịch, không dịch lắt nhắt từng câu
        boolean far = limit != Long.MAX_VALUE && f.start > p + m.aheadLimitMs() / 2;
        boolean go = waiting >= size || f.start < p + 90_000 || (!far && (soundDone || capped || now - f.added > 20_000));
        if (!go) return;
        for (int i = first; i < lines.size() && batch.size() < size; i++) {
            Line l = lines.get(i);
            if (l.start > limit) break;
            if (l.tr == null && !l.old) batch.add(l);
        }
        for (int i = first - 1; i >= 0 && context.size() < 6; i--) {
            Line l = lines.get(i);
            if (l.tr != null && !l.tr.isEmpty() && !l.old) context.add(0, new Mt.Item(l.text, l.tr));
        }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { }
    }

    // ------------------------------------------------------------------ PlayerM hỏi

    /** Các câu chạm khoảng [from, to]. */
    List<Object> cues(long from, long to) {
        if (live != null) return live.cues(from, to);
        return ownCues(from, to);
    }

    /** Số đổi khi danh sách câu đổi (thêm, bớt, dịch thêm câu). */
    synchronized long rev() {
        if (live != null) return live.rev();
        long h = lines.size();
        for (Line l : lines) h = h * 31 + l.start + (l.tr == null ? 0 : 7 + l.tr.hashCode()) + (l.old ? 1 : 0);
        return h;
    }

    private synchronized List<Object> ownCues(long from, long to) {
        List<Object> out = new ArrayList<>();
        for (Line l : lines) {
            if (l.end < from) continue;
            if (l.start > to) break;
            Map<String, Object> o = Json.of("s", l.start, "e", l.end, "t", l.text);
            if (l.tr != null) o.put("tr", l.tr);
            if (!l.spoken.isEmpty()) o.put("l", l.spoken);
            out.add(o);
        }
        return out;
    }

    Map<String, Object> status() {
        if (live != null) return live.status();
        return ownStatus();
    }

    private synchronized Map<String, Object> ownStatus() {
        int n = lines.size(), tr = 0;
        long heard = 0;
        for (Line l : lines) if (l.tr != null) tr++;
        for (long[] r : done) heard += r[1] - r[0];
        if (curRange != null) heard += curRange[1] - curRange[0];
        StringBuilder sb = new StringBuilder();
        if (SUBS.equals(mode)) sb.append("Dịch phụ đề có sẵn · ").append(n).append(" câu");
        else {
            if (!"auto".equals(heardLang)) sb.append("Nghe ").append(Langs.name(heardLang));
            if (asr != null) sb.append(sb.length() > 0 ? " bằng " : "Nghe bằng ").append(asrName());
            if (denoiser != null) sb.append(" + lọc nhạc nền");
            if (vad instanceof WhisperSeg) sb.append(" + bắt giọng nhỏ");
            if (sb.length() > 0) sb.append(" · ");
            sb.append("đã nghe ").append(clock(heard)).append(" · ").append(n).append(" câu");
        }
        if (!target.isEmpty()) {
            sb.append(" · dịch ").append(tr).append('/').append(n);
            if (!trNote.isEmpty()) sb.append(" (").append(trNote).append(')');
            Mt m = mt;
            if (m instanceof HyMt && HyMt.secondsPerLine() > 0)
                sb.append("\n").append(m.name()).append(String.format(Locale.ROOT, " · %.1f giây/câu", HyMt.secondsPerLine()));
            else if (m instanceof Gemini) sb.append("\n").append(((Gemini) m).usage());
            else if (m instanceof Groq) sb.append("\n").append(m.name()).append(" · ").append(((Groq) m).usage());
            else if (m != null) sb.append("\nDịch bằng ").append(m.name());
        }
        return Json.of("id", id, "mode", mode, "text", sb.toString(), "error", error, "note", note,
                "lines", n, "translated", tr, "heardLang", heardLang, "parakeet", para,
                "heardTo", heardTo(posMs), "duration", durationMs, "srt", srtPath, "translating", trOn,
                "mt", mt == null ? "" : mt.name(), "trNote", trNote);
    }

    /** Tên mô hình trong tên file .srt: sensevoice, parakeet, zipformer, server. */
    private String asrTag() {
        if (asr != null) return asr.tag;
        if ("parakeet".equals(cacheAsr)) return "parakeet";
        if ("haas-ja".equals(cacheAsr)) return "haasja";
        if (asrChoice.startsWith("conn:")) return "server";
        String b = "auto".equals(asrChoice) ? "sensevoice" : asrChoice;
        int d = b.indexOf('-');
        return d > 0 ? b.substring(0, d) : b;
    }

    private String asrName() {
        Asr a = asr;
        if (a == null) return "";
        Models.Pack p = srv.models().get(a.id);
        OpenAi.Conn c = a instanceof Asr.Remote ? srv.conn(a.id) : null;
        return p != null ? p.title : c != null ? c.title : a.id;
    }

    /** Lấy note một lần (PlayerM hiện lên Dynamic Island). */
    String takeNote() {
        String n = note;
        note = "";
        return n;
    }

    // ------------------------------------------------------------------ lưu

    @SuppressWarnings("unchecked")
    private void load() {
        try {
            if (!cacheFile.isFile()) return;
            Map<String, Object> j = Json.obj(Files.readString(cacheFile.toPath(), StandardCharsets.UTF_8));
            synchronized (this) {
                for (Object r : Json.list(j, "done")) {
                    List<Object> a = (List<Object>) r;
                    if (a.size() == 2) addDone(new long[]{((Number) a.get(0)).longValue(), ((Number) a.get(1)).longValue()});
                }
                String trKey = target.isEmpty() ? "" : target;
                cacheNames = Names.of(Json.map(j, "names"));
                boolean renamed = false;
                // bảng tên đã đổi: chỉ câu có tên đó mới phải dịch lại
                if ("vi".equals(target)) {
                    Names diff = names.changedFrom(cacheNames);
                    if (!diff.isEmpty()) {
                        for (Object o : Json.list(j, "lines")) {
                            Map<String, Object> m = (Map<String, Object>) o;
                            String t = Json.str(m, "t", "");
                            if (!diff.in(List.of(t)).isEmpty()) m.remove("vi");
                        }
                        cacheNames = names;
                        renamed = true;
                        dirty = true;
                    }
                }
                for (Object o : Json.list(j, "lines")) {
                    Map<String, Object> m = (Map<String, Object>) o;
                    Line l = new Line();
                    l.start = Json.num(m, "s", 0);
                    l.end = Json.num(m, "e", 0);
                    l.text = Json.str(m, "t", "");
                    l.spoken = Json.str(m, "l", "");
                    if (!trKey.isEmpty() && m.containsKey(trKey)) {
                        String t = Json.str(m, trKey, "");
                        // bản cũ lưu cả câu bị bỏ sót thành "" (HANDOFF mục 47a): dịch lại một lần
                        if (t.isEmpty() ? Json.num(j, "trv", 0) >= 2 : !HyMt.bad(l.text, t)) l.tr = t;
                    }
                    if (!l.text.isEmpty()) lines.add(l);
                }
                // các bản dịch tiếng khác giữ lại để không mất khi lưu
                for (Object o : Json.list(j, "lines")) other.add((Map<String, Object>) o);
                srtKind = Json.str(j, "srt_kind", "");
                if (renamed && srtKind.equals(target)) srtKind = "orig"; // dịch lại xong thì lưu lại file .srt
                srtSaved = !srtKind.isEmpty();
                String hl = Json.str(j, "heard_lang", "");
                if (Langs.SV.contains(hl) || Langs.PK.contains(hl) || Langs.NANO.contains(hl)) heardLang = hl;
                cacheAsr = Json.str(j, "asr", "");
                cacheCut = Json.str(j, "cut", "");
                durationMs = Json.num(j, "duration", -1);
            }
        } catch (Exception e) {
            Log.w("không đọc được bộ nhớ đệm: " + e.getMessage());
        }
    }

    private final List<Map<String, Object>> other = new ArrayList<>();

    void save() {
        if (live != null) return;
        String out;
        synchronized (this) {
            if (!dirty && cacheFile.isFile()) return;
            List<Object> rs = new ArrayList<>();
            for (long[] d : done) rs.add(List.of(d[0], d[1]));
            if (curRange != null && curRange[1] - curRange[0] > 1000) rs.add(List.of(curRange[0], curRange[1]));
            Map<String, Map<String, Object>> old = new HashMap<>();
            for (Map<String, Object> o : other) old.put(Json.num(o, "s", 0) + "|" + Json.str(o, "t", ""), o);
            List<Object> ls = new ArrayList<>();
            for (Line l : lines) {
                if (l.old) continue;
                Map<String, Object> o = Json.of("s", l.start, "e", l.end, "t", l.text, "l", l.spoken);
                Map<String, Object> was = old.get(l.start + "|" + l.text);
                if (was != null) for (String k : new String[]{"vi", "en"}) if (was.containsKey(k)) o.put(k, was.get(k));
                if (!target.isEmpty() && l.tr != null && !l.draft) o.put(target, l.tr);
                ls.add(o);
            }
            Map<String, Object> j = Json.of("v", 1, "trv", 2, "key", filmKey, "done", rs, "lines", ls, "duration", durationMs);
            if (srtSaved) j.put("srt_kind", srtKind);
            if (!"auto".equals(heardLang)) j.put("heard_lang", heardLang);
            if (!cacheAsr.isEmpty()) j.put("asr", cacheAsr);
            if (!cacheCut.isEmpty()) j.put("cut", cacheCut);
            Names nm = "vi".equals(target) ? names : cacheNames;
            if (!nm.isEmpty()) j.put("names", nm.json());
            dirty = false;
            out = Json.write(j);
        }
        try {
            File tmp = new File(cacheFile.getPath() + ".tmp");
            Files.writeString(tmp.toPath(), out, StandardCharsets.UTF_8);
            Files.move(tmp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            Log.w("không lưu được bộ nhớ đệm: " + e.getMessage());
        }
    }

    /** Cả phim đã nghe (và dịch) xong: lưu .srt cạnh phim hoặc trong thư mục phụ đề của PlayerM. */
    private void maybeSrt() {
        String srt, name;
        synchronized (this) {
            if (!readerEnded || lines.isEmpty()) return;
            boolean wantTr = !target.isEmpty() && trOn;
            // đã lưu bản gốc mà giờ dịch xong thì lưu thêm bản dịch
            if (srtSaved && (!wantTr || srtKind.equals(target))) return;
            long last = 0;
            for (long[] d : done) { if (d[0] > last + 2000) return; last = d[1]; }
            if (done.isEmpty() || done.get(0)[0] > 2000) return;
            if (durationMs > 0 && last < durationMs - 5000) return;
            boolean translated = !target.isEmpty() && trOn;
            for (Line l : lines) if (l.old || (translated && (l.tr == null || l.draft))) return;
            StringBuilder sb = new StringBuilder();
            int k = 1;
            for (Line l : lines) {
                String t = target.isEmpty() || l.tr == null || l.tr.isEmpty() ? l.text : l.tr;
                sb.append(k++).append('\n').append(SubFile.srtTime(l.start)).append(" --> ").append(SubFile.srtTime(l.end))
                        .append('\n').append(t.replace("\n", " ")).append("\n\n");
            }
            srt = sb.toString();
            srtSaved = true;
            dirty = true;
            String base = title.isEmpty() ? "phim" : title.replaceAll("\\.[A-Za-z0-9]{2,4}$", "");
            String model = SUBS.equals(mode) ? "" : asrTag() + ".";
            String lang = !translated ? ("vi".equals(heardLang) ? "vi" : "goc") : target;
            srtKind = translated ? target : "orig";
            name = base.replaceAll("[\\\\/:*?\"<>|]", "_") + (SUBS.equals(mode) ? ".dich." : ".ai.") + model + lang + ".srt";
        }
        File dir = null;
        File video = url.matches("^[A-Za-z]:[\\\\/].*") || url.startsWith("\\\\") || url.startsWith("/") ? new File(url) : null;
        if (video != null && video.getParentFile() != null && video.getParentFile().canWrite()) dir = video.getParentFile();
        if (dir == null) dir = srv.subsDir();
        File f = new File(dir, name);
        try {
            Files.writeString(f.toPath(), "\uFEFF" + srt, StandardCharsets.UTF_8);
            srtPath = f.getAbsolutePath();
            note("Đã lưu phụ đề cả phim: " + f.getName());
        } catch (IOException e) {
            Log.w("không lưu được .srt: " + e.getMessage());
        }
        save();
    }

    // ------------------------------------------------------------------ nhỏ

    static String clock(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    static String sha1(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
