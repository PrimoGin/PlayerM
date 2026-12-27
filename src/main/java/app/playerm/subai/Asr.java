package app.playerm.subai;

import com.k2fsa.sherpa.onnx.FeatureConfig;
import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizerResult;
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig;
import com.k2fsa.sherpa.onnx.SileroVadModelConfig;
import com.k2fsa.sherpa.onnx.SpeechSegment;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;

import java.io.IOException;
import java.util.Locale;

/**
 * Mô hình nghe. Hai kiểu: sherpa-onnx trên máy (dựng từ thông số của gói mô hình: sensevoice, transducer,
 * nemo_transducer) hoặc máy chủ AI trên máy theo chuẩn OpenAI (/v1/audio/transcriptions).
 */
public abstract class Asr {

    /** Chữ nghe được và tiếng (mã hai chữ, "" nếu mô hình không nói). */
    public static final class Heard {
        public final String text, lang;
        /** Giờ (giây, tính từ đầu đoạn tiếng) của từng mẩu chữ; null khi mô hình không cho. */
        public final String[] tokens;
        public final float[] times;
        Heard(String text, String lang) { this(text, lang, null, null); }
        Heard(String text, String lang, String[] tokens, float[] times) {
            this.text = text;
            this.lang = lang;
            boolean ok = tokens != null && times != null && tokens.length > 0 && tokens.length == times.length;
            this.tokens = ok ? tokens : null;
            this.times = ok ? times : null;
        }
    }

    /** Tên ngắn để đặt tên file .srt: sensevoice, parakeet, zipformer… */
    public final String tag;
    /** Gói hoặc kết nối. */
    public final String id;

    protected Asr(String id, String tag) {
        this.id = id;
        this.tag = tag;
    }

    public abstract Heard hear(float[] samples) throws IOException;

    /** Mô hình chỉ nghe được tiếng này (Zipformer: "vi"); null = nhiều tiếng. */
    public String fixedLang() { return null; }

    /** Nói được tiếng đã nghe (SenseVoice) để bỏ phiếu chọn ngôn ngữ phim. */
    public boolean tellsLang() { return false; }

    /** Mô hình tự nhận tiếng rồi giữ một tiếng cho cả phim (Cohere Nano): tiếng đang giữ; null = chưa chắc. */
    public String heldLang() { return null; }

    public void release() { }

    // ------------------------------------------------------------------ sherpa-onnx

    private static volatile boolean loaded;

    /** Nạp thư viện sherpa-onnx (onnxruntime + jni) từ thư mục đi kèm, một lần. */
    public static synchronized void loadNative() {
        if (loaded) return;
        if (System.getProperty("sherpa_onnx.native.path") == null) {
            java.io.File d = Tools.sherpaDir();
            if (d.isDirectory()) System.setProperty("sherpa_onnx.native.path", d.getAbsolutePath());
        }
        com.k2fsa.sherpa.onnx.LibraryUtils.load();
        loaded = true;
    }

    /** Mô hình nghe gần nhất đang chạy bằng gì ("card" / "cpu", rỗng = chưa nghe), để PlayerM hiện. */
    static volatile String running = "";

    static int threads() { return Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() / 2)); }

    /** Một mô hình sherpa-onnx dựng từ gói. [language]: SenseVoice nghe tiếng nào ("auto" = tự đoán từng câu). */
    public static final class Sherpa extends Asr {
        private OfflineRecognizer rec;
        private final OfflineModelConfig.Builder mc;
        /** "directml" (nghe bằng card) hoặc "cpu". */
        private String provider;
        private final Models.Pack pack;
        private final String language;
        /** Báo PlayerM đang nghe bằng card hay CPU ({@link #running}); bản đo tốc độ thì không. */
        private final boolean report;
        /** Đã ghi file đánh dấu của {@link CardGuard} (mở trên card, chưa nghe xong câu đầu). */
        private boolean guarded;

        private void unguard() {
            if (guarded) { guarded = false; CardGuard.done(pack.id); }
        }

        public Sherpa(Models models, Models.Pack p, String language) throws IOException {
            this(models, p, language, null, true);
        }

        /** [force]: "directml" / "cpu" (đo tốc độ), null = theo tiến trình ({@link Tools#asrProvider()}). */
        public Sherpa(Models models, Models.Pack p, String language, String force, boolean report) throws IOException {
            super(p.id, tagOf(p));
            this.report = report;
            loadNative();
            this.pack = p;
            this.language = language == null || language.isEmpty() ? "auto" : language;
            mc = OfflineModelConfig.builder();
            String eng = p.engine;
            switch (eng) {
                case "sensevoice":
                    mc.setSenseVoice(OfflineSenseVoiceModelConfig.builder()
                            .setModel(path(models, p, "model"))
                            .setLanguage(this.language)
                            .setInverseTextNormalization(true).build());
                    break;
                case "qwen3asr":
                    // Qwen3-ASR: tokenizer là thư mục (merges.txt, vocab.json, tokenizer_config.json), không có tokens.txt
                    mc.setQwen3Asr(com.k2fsa.sherpa.onnx.OfflineQwen3AsrModelConfig.builder()
                            .setConvFrontend(path(models, p, "convFrontend"))
                            .setEncoder(path(models, p, "encoder"))
                            .setDecoder(path(models, p, "decoder"))
                            .setTokenizer(dirPath(models, p, "tokenizer")).build());
                    break;
                case "cohere":
                    // tiếng đặt theo từng câu lúc nghe, xem hearNano
                    mc.setCohereTranscribe(com.k2fsa.sherpa.onnx.OfflineCohereTranscribeModelConfig.builder()
                            .setEncoder(path(models, p, "encoder"))
                            .setDecoder(path(models, p, "decoder"))
                            .setLanguage("en").build());
                    if (!"auto".equals(this.language)) held = this.language;
                    break;
                case "moonshine":
                    mc.setMoonshine(com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig.builder()
                            .setEncoder(path(models, p, "encoder"))
                            .setMergedDecoder(path(models, p, "mergedDecoder")).build());
                    break;
                case "transducer":
                case "nemo_transducer":
                    mc.setTransducer(OfflineTransducerModelConfig.builder()
                            .setEncoder(path(models, p, "encoder"))
                            .setDecoder(path(models, p, "decoder"))
                            .setJoiner(path(models, p, "joiner")).build());
                    mc.setModelType(eng);
                    break;
                default:
                    throw new IOException("chưa biết kiểu mô hình \"" + eng + "\" của gói " + p.title);
            }
            mc.setTokens(p.param("tokens").isEmpty() ? "" : path(models, p, "tokens"));
            mc.setNumThreads(threads());
            mc.setDebug(false);
            provider = force != null ? force : Tools.asrProvider();
            if (report && !"cpu".equals(provider) && CardGuard.isBad(p.id)) {
                Log.w(p.title + " từng làm văng SubAI trên card này: nghe bằng CPU (đo tốc độ chạy được trên card thì dùng lại card)");
                provider = "cpu";
            }
            guarded = report && !"cpu".equals(provider);
            if (!"cpu".equals(provider)) {
                Log.i(p.title + ": mở trên card (DirectML), card chọn \"" + System.getenv("PLAYERM_DML_ADAPTER") + "\"" + (report ? "" : " (đo tốc độ)"));
                if (guarded) CardGuard.opening(p.id);
            }
            try {
                rec = open(provider);
            } catch (Throwable e) {
                if (!"cpu".equals(provider)) {
                    Log.w(p.title + " không mở được trên card (" + msg(e) + "), nghe bằng CPU");
                    provider = "cpu";
                    unguard();
                    try {
                        rec = open(provider);
                    } catch (Throwable e2) {
                        throw new IOException("không mở được " + p.title + ": " + msg(e2));
                    }
                } else {
                    throw new IOException("không mở được " + p.title + ": " + msg(e));
                }
            }
            Log.i(p.title + " nghe bằng " + ("cpu".equals(provider) ? "CPU" : "card (DirectML)") + (report ? "" : " (đo tốc độ)"));
            if (report) running = runsOn();
        }

        private OfflineRecognizer open(String prov) {
            // DirectML: một luồng là đủ (card làm việc); CPU: nhiều luồng
            mc.setNumThreads("cpu".equals(prov) ? threads() : 1);
            mc.setProvider(prov);
            OfflineRecognizerConfig rc = OfflineRecognizerConfig.builder()
                    .setFeatureConfig(FeatureConfig.builder().setSampleRate(Audio.RATE).setFeatureDim(80).setDither(0f).build())
                    .setOfflineModelConfig(mc.build())
                    .setDecodingMethod("greedy_search").build();
            return new OfflineRecognizer(rc);
        }

        private static String msg(Throwable e) { return e.getMessage() == null ? e.toString() : e.getMessage(); }

        /** "card" hay "cpu": mô hình này đang nghe bằng gì. */
        public String runsOn() { return "cpu".equals(provider) ? "cpu" : "card"; }

        private static String tagOf(Models.Pack p) {
            String id = p.id.toLowerCase(Locale.ROOT);
            if (id.equals("haas-ja")) return "haasja";
            if (id.equals("qwen3-asr")) return "qwen3asr";
            if (id.equals("cohere-nano")) return "coherenano";
            if (id.startsWith("moon-")) return "moonshine";
            int dash = id.indexOf('-');
            return dash > 0 ? id.substring(0, dash) : id;
        }

        private static String path(Models models, Models.Pack p, String key) throws IOException {
            String name = p.param(key);
            if (name.isEmpty()) throw new IOException("gói " + p.title + " thiếu thông số \"" + key + "\"");
            java.io.File f = models.file(p, name);
            if (!f.isFile()) throw new IOException("chưa tải xong " + p.title + " (" + name + ")");
            return f.getAbsolutePath();
        }

        private static String dirPath(Models models, Models.Pack p, String key) throws IOException {
            java.io.File d = models.file(p, p.param(key));
            if (!d.isDirectory()) throw new IOException("chưa tải xong " + p.title + " (" + p.param(key) + ")");
            return d.getAbsolutePath();
        }

        public String language() { return language; }

        @Override public String fixedLang() {
            return pack.languages.size() == 1 ? pack.languages.get(0) : null;
        }

        @Override public boolean tellsLang() { return "sensevoice".equals(pack.engine); }

        @Override
        public synchronized Heard hear(float[] samples) throws IOException {
            try {
                Heard h = hearOnce(samples);
                unguard();
                return h;
            } catch (Throwable e) {
                unguard();
                if ("cpu".equals(provider)) throw e instanceof IOException ? (IOException) e : new IOException(msg(e));
                // mô hình có phép tính card không chạy được: chuyển hẳn sang CPU rồi nghe lại câu này
                Log.w(pack.title + " lỗi khi nghe trên card (" + msg(e) + "), chuyển sang CPU");
                try { rec.release(); } catch (Throwable ignored) { }
                provider = "cpu";
                if (report) running = "cpu";
                try {
                    rec = open(provider);
                } catch (Throwable e2) {
                    throw new IOException("không mở được " + pack.title + ": " + msg(e2));
                }
                return hearOnce(samples);
            }
        }

        // ---- Cohere Transcribe 2.0 Nano (HANDOFF mục 47e, chuyển từ readerPM AutoSub.hearNano)

        private volatile String held;
        private final java.util.Map<String, Integer> votes = new java.util.HashMap<>();
        private int voted;

        @Override public String heldLang() { return held; }

        /**
         * sherpa-onnx 2.0.4 dừng ở 6 token mỗi giây tiếng, người nói nhanh bị cụt câu: câu chạm trần thì nghe lại với im
         * lặng nối sau, lấy bản dài hơn.
         */
        private Heard hearNano(float[] x) {
            String[] out = new String[1];
            int n = nanoPass(x, out);
            String t = out[0];
            if (n > 0 && n >= (int) (x.length * 6L / Audio.RATE) - 1) {
                nanoPass(java.util.Arrays.copyOf(x, x.length * 2 + 3 * Audio.RATE), out);
                if (out[0].length() > t.length()) t = out[0];
            }
            String l = held != null ? held : Langs.script(t);
            if (held == null) voteNano(l, x.length);
            return new Heard(t, l);
        }

        private int nanoPass(float[] x, String[] out) {
            OfflineStream os = rec.createStream();
            try {
                // trong bản bọc, use_itn = 0 nghĩa là tự nhận tiếng
                os.setOption("language", held != null ? held : "en");
                os.setOption("use_itn", held != null ? "1" : "0");
                os.acceptWaveform(x, Audio.RATE);
                rec.decode(os);
                OfflineRecognizerResult r = rec.getResult(os);
                out[0] = r.getText() == null ? "" : r.getText().trim();
                return r.getTokens() == null ? 0 : r.getTokens().length;
            } finally {
                os.release();
            }
        }

        /** Nano không cho biết nghe tiếng gì: 12 câu dài mà ba phần tư cùng một tiếng (theo chữ viết) thì giữ tiếng đó. */
        private void voteNano(String l, int samples) {
            if (samples < Audio.RATE || voted >= 60) return;
            voted++;
            if (!l.isEmpty()) votes.merge(l, 1, Integer::sum);
            if (voted < 12) return;
            for (java.util.Map.Entry<String, Integer> e : votes.entrySet())
                if (e.getValue() * 4 >= voted * 3) { held = e.getKey(); return; }
        }

        private Heard hearOnce(float[] samples) {
            if ("cohere".equals(pack.engine)) return hearNano(samples);
            float[] x = pack.louder ? louder(samples) : samples;
            OfflineStream os = rec.createStream();
            try {
                os.acceptWaveform(x, Audio.RATE);
                rec.decode(os);
                OfflineRecognizerResult r = rec.getResult(os);
                String text = r.getText() == null ? "" : r.getText();
                if ("vietCase".equals(pack.fix)) text = vietCase(text);
                String l = r.getLang() == null ? "" : r.getLang().replaceAll("[<|>]", "").trim();
                if (l.isEmpty() && fixedLang() != null) l = fixedLang();
                return new Heard(text, l, r.getTokens(), r.getTimestamps());
            } finally {
                os.release();
            }
        }

        @Override public void release() {
            unguard();
            try { rec.release(); } catch (Throwable ignored) { }
        }
    }

    /**
     * Tiếng nhỏ được nâng lên (Parakeet nghe sai khi tiếng rất nhỏ: sherpa-onnx issue 4024). Tối đa 8 lần,
     * đỉnh lên khoảng nửa thang; câu đã to để nguyên.
     */
    static float[] louder(float[] x) {
        float peak = 0;
        for (float v : x) peak = Math.max(peak, Math.abs(v));
        if (peak < 1e-4f || peak >= 0.25f) return x;
        float g = Math.min(8f, 0.5f / peak);
        float[] out = new float[x.length];
        for (int i = 0; i < x.length; i++) out[i] = x[i] * g;
        return out;
    }

    /** Zipformer tiếng Việt viết hoa không dấu câu ("XIN CHÀO"): viết thường, hoa chữ đầu. */
    static String vietCase(String t) {
        if (t == null) return null;
        String s = t.trim().replaceAll("\\s+", " ").toLowerCase(new Locale("vi"));
        if (s.isEmpty()) return s;
        int cp = s.codePointAt(0);
        return new String(Character.toChars(Character.toUpperCase(cp))) + s.substring(Character.charCount(cp));
    }

    // ------------------------------------------------------------------ lọc nhạc nền

    /** DPDFNet: lọc tiếng ồn, nhạc nền khỏi từng câu trước khi nghe (theo readerPM). Lỗi thì trả câu như cũ. */
    public static final class Denoiser {
        private final com.k2fsa.sherpa.onnx.OfflineSpeechDenoiser d;

        public Denoiser(java.io.File model) throws IOException {
            loadNative();
            if (!model.isFile()) throw new IOException("chưa tải DPDFNet");
            try {
                d = new com.k2fsa.sherpa.onnx.OfflineSpeechDenoiser(com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserConfig.builder()
                        .setModel(com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig.builder()
                                .setDpdfnet(com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserDpdfNetModelConfig.builder()
                                        .setModel(model.getAbsolutePath()).build())
                                .setNumThreads(1).setDebug(false).setProvider("cpu").build())
                        .build());
            } catch (Throwable e) {
                throw new IOException("không mở được DPDFNet: " + e.getMessage());
            }
        }

        public float[] clean(float[] x) {
            try {
                com.k2fsa.sherpa.onnx.DenoisedAudio a = d.run(x, Audio.RATE);
                float[] y = a.getSamples();
                return y != null && y.length > 0 && a.getSampleRate() == Audio.RATE ? y : x;
            } catch (Throwable e) {
                return x;
            }
        }

        public void release() { try { d.release(); } catch (Throwable ignored) { } }
    }

    // ------------------------------------------------------------------ máy chủ AI

    public static final class Remote extends Asr {
        private final OpenAi.Conn c;
        private final String lang;

        public Remote(OpenAi.Conn c, String lang) {
            super(c.id, "server");
            this.c = c;
            this.lang = lang == null ? "" : lang;
        }

        @Override
        public Heard hear(float[] samples) throws IOException {
            return new Heard(OpenAi.transcribe(c, samples, lang), Langs.SV.contains(lang) || Langs.PK.contains(lang) ? lang : "");
        }
    }

    // ------------------------------------------------------------------ cắt câu

    /** Bộ dò tiếng nói, cắt phim thành từng câu: Silero (mặc định) hoặc WhisperSeg. */
    interface Cut {
        void accept(float[] window);
        boolean empty();
        SpeechSegment front();
        void pop();
        void flush();
        void reset();
        void release();
        /** Đã quyết xong tới mẫu thứ mấy (từ lúc reset); -1 = tới đâu xong tới đó. */
        default long settled() { return -1; }
    }

    /** Silero VAD với thông số cho phim (giống readerPM). */
    public static final class Cutter implements Cut {
        private final Vad vad;

        public Cutter(java.io.File model) throws IOException {
            loadNative();
            if (!model.isFile()) throw new IOException("chưa tải Silero VAD");
            SileroVadModelConfig sc = SileroVadModelConfig.builder()
                    .setModel(model.getAbsolutePath())
                    // phim: giọng nói chen nhạc nhỏ hơn với bộ dò; "Vâng." ngắn hay câu dài vẫn là một câu
                    .setThreshold(0.4f)
                    .setMinSilenceDuration(0.5f)
                    .setMinSpeechDuration(0.2f)
                    .setWindowSize(512)
                    .setMaxSpeechDuration(15f).build();
            VadModelConfig vc = VadModelConfig.builder().setSileroVadModelConfig(sc).setSampleRate(Audio.RATE)
                    .setNumThreads(1).setProvider("cpu").setDebug(false).build();
            try {
                vad = new Vad(vc);
            } catch (Throwable e) {
                throw new IOException("không mở được Silero VAD: " + e.getMessage());
            }
        }

        public void accept(float[] window) { vad.acceptWaveform(window); }

        public boolean empty() { return vad.empty(); }

        public SpeechSegment front() { return vad.front(); }

        public void pop() { vad.pop(); }

        public void flush() { vad.flush(); }

        public void reset() { vad.reset(); }

        public void release() { try { vad.release(); } catch (Throwable ignored) { } }
    }
}
