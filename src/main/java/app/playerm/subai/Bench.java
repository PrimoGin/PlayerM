package app.playerm.subai;

import com.k2fsa.sherpa.onnx.SpeechSegment;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Đo tốc độ nghe (HANDOFF mục 21): đọc một đoạn tiếng phim (mặc định 30 giây từ chỗ đang xem), cắt câu bằng
 * Silero VAD, rồi cho từng mô hình nghe đã tải nghe cùng các câu đó, một lần bằng card (DirectML, nếu tiến trình
 * đang chạy bản sherpa-dml) và một lần bằng CPU. Mỗi lần: thời gian mở mô hình, lần nghe đầu (card phải dựng
 * phép tính nên chậm, không tính) và thời gian nghe cả đoạn. Mỗi lúc chỉ một lần đo.
 */
final class Bench {
    private Bench() { }

    /** Kiểu mô hình sherpa-onnx đo được (máy chủ AI không đo). */
    private static final Set<String> ENGINES = Set.of("sensevoice", "transducer", "nemo_transducer", "qwen3asr", "moonshine");

    /** Kết quả một lần nghe (một mô hình, một cách chạy). */
    static final class Run {
        String how = "";          // "card" / "cpu"
        long openMs = -1, firstMs = -1, hearMs = -1;
        boolean fellBack;         // xin card nhưng mô hình về CPU (mở lỗi hoặc nghe lỗi trên card)
        String error = "", text = "";

        Map<String, Object> json() {
            return Json.of("how", how, "openMs", openMs, "firstMs", firstMs, "hearMs", hearMs,
                    "fellBack", fellBack, "error", error, "text", text);
        }
    }

    static final class Row {
        String id = "", title = "", gpuNote = "";
        final List<Run> runs = new ArrayList<>();
    }

    private static volatile Thread thread;
    private static volatile boolean cancel;
    private static volatile String step = "", error = "";
    private static volatile long clipMs, speechMs, measuredMs;
    private static volatile int segments;
    private static volatile boolean card, done;
    private static final List<Row> rows = new ArrayList<>();

    static synchronized void start(Server srv, Map<String, Object> o) {
        if (thread != null && thread.isAlive()) throw new IllegalArgumentException("đang đo, đợi xong hoặc bấm Dừng");
        String url = Json.str(o, "url", "");
        if (url.isEmpty()) throw new IllegalArgumentException("thiếu đường dẫn phim");
        Map<String, Object> hm = Json.map(o, "headers");
        if (hm != null && !hm.isEmpty()) {
            Map<String, String> h = new java.util.LinkedHashMap<>();
            for (Map.Entry<String, Object> e : hm.entrySet()) h.put(e.getKey(), String.valueOf(e.getValue()));
            Audio.HEADERS.put(url, h);
        }
        if (Json.bool(o, "hls", false)) Audio.HLS.add(url);
        long pos = Json.num(o, "position", 0);
        int seconds = (int) Math.max(10, Math.min(120, Json.num(o, "seconds", 30)));
        String audioLang = Json.str(o, "audioLang", "");
        int audioIndex = (int) Json.num(o, "audioIndex", -1);
        cancel = false;
        done = false;
        error = "";
        step = "Đang đọc tiếng phim…";
        clipMs = speechMs = measuredMs = 0;
        segments = 0;
        card = "directml".equals(Tools.asrProvider());
        synchronized (rows) { rows.clear(); }
        thread = new Thread(() -> {
            try {
                run(srv.models(), url, pos, seconds, audioLang, audioIndex);
                step = cancel ? "Đã dừng" : "Xong";
            } catch (Throwable e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
                step = "Lỗi";
                Log.w("đo tốc độ nghe: " + error);
            } finally {
                done = true;
            }
        }, "subai-do-toc-do");
        thread.setDaemon(true);
        thread.start();
    }

    static void cancel() { cancel = true; }

    static Map<String, Object> status() {
        List<Object> out = new ArrayList<>();
        synchronized (rows) {
            for (Row r : rows) {
                List<Object> runs = new ArrayList<>();
                for (Run x : r.runs) runs.add(x.json());
                out.add(Json.of("id", r.id, "title", r.title, "gpuNote", r.gpuNote, "runs", runs));
            }
        }
        Thread t = thread;
        return Json.of("running", t != null && t.isAlive(), "done", done, "step", step, "error", error,
                "clipMs", clipMs, "speechMs", speechMs, "measuredMs", measuredMs, "segments", segments, "card", card,
                "cardName", card ? String.valueOf(System.getenv("PLAYERM_DML_ADAPTER")) : "",
                "sherpaDml", Tools.hasSherpaDml(), "rows", out);
    }

    // ------------------------------------------------------------------ đo

    private static void run(Models m, String url, long pos, int seconds, String audioLang, int audioIndex) throws Exception {
        List<float[]> segs = cut(m, readClip(url, pos, seconds, audioLang, audioIndex));
        if (cancel) return;
        segments = segs.size();
        long sp = 0;
        for (float[] s : segs) sp += s.length * 1000L / Audio.RATE;
        speechMs = sp;
        measuredMs = measuredSpeechMs(segs);
        if (segs.isEmpty()) throw new IOException("đoạn này không có tiếng nói: tua tới chỗ có thoại rồi đo lại");

        List<Models.Pack> packs = new ArrayList<>();
        for (Models.Pack p : m.all())
            if ("asr".equals(p.kind) && !p.hidden && ENGINES.contains(p.engine) && m.ready(p.id)) packs.add(p);
        if (packs.isEmpty()) throw new IOException("chưa tải mô hình nghe nào");

        for (Models.Pack p : packs) {
            if (cancel) return;
            Row r = new Row();
            r.id = p.id;
            r.title = p.title;
            r.gpuNote = p.gpuNote;
            synchronized (rows) { rows.add(r); }
            for (String how : card ? new String[]{"card", "cpu"} : new String[]{"cpu"}) {
                if (cancel) return;
                step = "Đang đo " + p.title + " bằng " + ("card".equals(how) ? "card" : "CPU") + "…";
                Run x = new Run();
                x.how = how;
                synchronized (rows) { r.runs.add(x); }
                once(m, p, how, segs, x);
                Log.i("đo tốc độ nghe · " + p.title + " · " + how + (x.fellBack ? " (về CPU)" : "") + " · mở " + x.openMs
                        + " ms · lần đầu " + x.firstMs + " ms · nghe " + x.hearMs + " ms / " + measuredMs + " ms tiếng"
                        + (x.error.isEmpty() ? "" : " · lỗi: " + x.error));
            }
        }
    }

    private static void once(Models m, Models.Pack p, String how, List<float[]> segs, Run x) {
        Asr.Sherpa asr = null;
        try {
            long t0 = System.nanoTime();
            asr = new Asr.Sherpa(m, p, "auto", "card".equals(how) ? "directml" : "cpu", false);
            x.openMs = (System.nanoTime() - t0) / 1_000_000;
            if ("card".equals(how) && !"card".equals(asr.runsOn())) x.fellBack = true;
            // lần đầu: card dựng phép tính, chậm hơn hẳn; tính riêng
            t0 = System.nanoTime();
            StringBuilder text = new StringBuilder(asr.hear(segs.get(0)).text.trim());
            x.firstMs = (System.nanoTime() - t0) / 1_000_000;
            t0 = System.nanoTime();
            for (int i = 1; i < segs.size() && !cancel; i++) {
                String t = asr.hear(segs.get(i)).text.trim();
                if (!t.isEmpty() && text.length() < 200) text.append(text.length() > 0 ? " " : "").append(t);
            }
            // chỉ một câu: lấy lần nghe thứ hai của chính câu đó làm số đo
            if (segs.size() == 1 && !cancel) asr.hear(segs.get(0));
            x.hearMs = (System.nanoTime() - t0) / 1_000_000;
            if ("card".equals(how) && !"card".equals(asr.runsOn())) x.fellBack = true;
            x.text = text.length() > 120 ? text.substring(0, 120) + "…" : text.toString();
        } catch (Throwable e) {
            x.error = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally {
            if (asr != null) asr.release();
        }
    }

    /** Số giây tiếng phim (đã đo) để dùng: tổng tiếng của các câu, trừ câu đầu khi có hơn một câu. */
    static long measuredSpeechMs(List<float[]> segs) {
        if (segs.size() <= 1) return segs.isEmpty() ? 0 : segs.get(0).length * 1000L / Audio.RATE;
        long ms = 0;
        for (int i = 1; i < segs.size(); i++) ms += segs.get(i).length * 1000L / Audio.RATE;
        return ms;
    }

    /** Đọc [seconds] giây tiếng (16 kHz, một kênh) từ [pos]. */
    private static float[] readClip(String url, long pos, int seconds, String audioLang, int audioIndex) throws Exception {
        Audio.Probe probe = Audio.probe(url);
        Audio.Track track = Audio.pick(probe, audioLang, audioIndex);
        if (track == null) throw new IOException("phim không có tiếng");
        int want = seconds * Audio.RATE;
        float[] buf = new float[want];
        int[] got = {0};
        Object lock = new Object();
        boolean[] ended = {false};
        Audio.Reader rd = new Audio.Reader(url, pos, track, new Audio.Sink() {
            @Override public void chunk(short[] pcm, int n, long posMs) throws InterruptedException {
                synchronized (lock) {
                    int k = Math.min(n, want - got[0]);
                    for (int i = 0; i < k; i++) buf[got[0] + i] = pcm[i] / 32768f;
                    got[0] += k;
                    if (got[0] >= want) { ended[0] = true; lock.notifyAll(); throw new InterruptedException(); }
                }
            }

            @Override public void end(boolean complete) {
                synchronized (lock) { ended[0] = true; lock.notifyAll(); }
            }
        });
        long deadline = System.currentTimeMillis() + 120_000;
        synchronized (lock) {
            while (!ended[0] && !cancel && System.currentTimeMillis() < deadline) lock.wait(500);
        }
        rd.stop();
        int n;
        synchronized (lock) { n = got[0]; }
        if (n < Audio.RATE) throw new IOException("không đọc được tiếng phim ở chỗ này");
        clipMs = n * 1000L / Audio.RATE;
        return n == want ? buf : java.util.Arrays.copyOf(buf, n);
    }

    /** Cắt câu như lúc nghe phim (Silero VAD, cùng thông số). */
    private static List<float[]> cut(Models m, float[] x) throws IOException {
        step = "Đang cắt câu…";
        Models.Pack v = m.get("silero-vad");
        if (v == null || !m.ready(v.id)) throw new IOException("chưa tải Silero VAD");
        Asr.Cutter vad = new Asr.Cutter(m.file(v, "silero_vad.onnx"));
        List<float[]> out = new ArrayList<>();
        try {
            float[] win = new float[512];
            for (int i = 0; i + 512 <= x.length; i += 512) {
                System.arraycopy(x, i, win, 0, 512);
                vad.accept(win.clone());
                drain(vad, out);
            }
            vad.flush();
            drain(vad, out);
        } finally {
            vad.release();
        }
        return out;
    }

    private static void drain(Asr.Cutter vad, List<float[]> out) {
        while (!vad.empty()) {
            SpeechSegment s = vad.front();
            vad.pop();
            float[] smp = s.getSamples();
            if (smp != null && smp.length >= Audio.RATE / 5) out.add(smp);
        }
    }
}
