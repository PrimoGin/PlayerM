package app.playerm.subai;

import com.k2fsa.sherpa.onnx.SpeechSegment;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Cắt câu bằng WhisperSeg (TransWithAI/Whisper-Vad-EncDec-ASMR-onnx, MIT): bộ dò tiếng nói học từ khoảng 500 giờ tiếng Nhật nói
 * nhỏ, thì thầm, bắt được những câu Silero bỏ qua (HANDOFF mục 53, 54). Mô hình nhìn từng cửa sổ 30 giây, trả một số cho mỗi
 * 20 ms. Cửa sổ đi gối nhau: 1,5 giây cuối chưa tin (chưa thấy phần sau), để cửa sổ kế nhìn lại cùng 3 giây trước đó.
 */
final class WhisperSeg implements Asr.Cut {
    private static final int RATE = Audio.RATE, FRAME = RATE / 50, WINDOW = RATE * 30, TAIL = RATE * 3 / 2, BACK = RATE * 3, FIRST = RATE * 10;
    /** Ngưỡng theo WhisperJAV; im 0,5 giây mới hết câu, câu dài nhất 15 giây như Silero của PlayerM (câu vụn thì dịch kém). */
    private static final float ON = 0.35f, OFF = 0.20f;
    private static final int SILENCE = 25, SHORTEST = 10, LONGEST = 750;

    private final Ort ort;
    private final Mel mel = new Mel();
    private final ArrayDeque<SpeechSegment> out = new ArrayDeque<>();

    private float[] buf = new float[RATE * 50];
    private int len;
    /** Chỗ của buf[0], của cửa sổ kế, và tới đâu đã quyết xong; tính bằng mẫu từ lúc reset. */
    private long bufAt, winAt, judged;
    private boolean on;
    private long start, quiet = -1;
    private float[] probs = new float[LONGEST + 2];
    private int probN;

    WhisperSeg(File model) throws IOException {
        if (!model.isFile()) throw new IOException("chưa tải WhisperSeg");
        ort = new Ort(model, Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)), 1, Mel.BANDS, Mel.FRAMES);
    }

    @Override
    public void accept(float[] x) {
        if (len + x.length > buf.length) buf = Arrays.copyOf(buf, Math.max(buf.length * 2, len + x.length));
        System.arraycopy(x, 0, buf, len, x.length);
        len += x.length;
        long have = bufAt + len - winAt;
        // vừa tua hay vừa mở phim: 10 giây đầu là nghe luôn, khỏi đợi đủ 30 giây
        if (have >= WINDOW || (judged == 0 && have >= FIRST)) look(false);
    }

    private void look(boolean last) {
        long end = bufAt + len;
        int n = (int) Math.min(WINDOW, end - winAt);
        boolean all = last && winAt + n >= end;
        int upto = all ? (n + FRAME - 1) / FRAME : (n - TAIL) / FRAME;
        int from = (int) ((judged - winAt) / FRAME);
        float[] p;
        try {
            p = ort.run(mel.of(buf, (int) (winAt - bufAt), n));
        } catch (IOException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        for (int i = from; i < upto && i < p.length; i++) step(winAt / FRAME + i, (float) (1 / (1 + Math.exp(-p[i]))));
        judged = winAt + (long) upto * FRAME;
        winAt = Math.max(winAt, judged - BACK);
        long keep = on ? Math.min(winAt, start * FRAME) : winAt;
        int cut = (int) Math.max(0, Math.min(len, keep - bufAt));
        if (cut > 0) {
            System.arraycopy(buf, cut, buf, 0, len - cut);
            len -= cut;
            bufAt += cut;
        }
    }

    /** Một khung 20 ms, xác suất có tiếng nói [p]. */
    private void step(long f, float p) {
        if (!on) {
            if (p < ON) return;
            on = true;
            start = f;
            quiet = -1;
            probN = 0;
        }
        if (probN < probs.length) probs[probN++] = p;
        if (f - start >= LONGEST) {
            // quá dài: cắt ở chỗ nói nhỏ nhất trong 40% cuối, phần sau là câu mới
            int at = LONGEST * 3 / 5;
            for (int i = at; i < LONGEST; i++) if (probs[i] < probs[at]) at = i;
            emit(start, start + at);
            System.arraycopy(probs, at, probs, 0, probN - at);
            probN -= at;
            start += at;
            if (quiet >= 0 && quiet < start) quiet = start;
        }
        if (p >= ON) quiet = -1;
        else if (p < OFF && quiet < 0) quiet = f;
        if (quiet >= 0 && f - quiet >= SILENCE) {
            if (quiet - start >= SHORTEST) emit(start, quiet);
            on = false;
        }
    }

    private void emit(long a, long b) {
        int i = (int) (a * FRAME - bufAt), j = (int) Math.min(len, b * FRAME - bufAt);
        if (i >= 0 && j > i) out.add(new SpeechSegment(a * FRAME, Arrays.copyOfRange(buf, i, j)));
    }

    @Override
    public void flush() {
        while (judged < bufAt + len) look(true);
        if (on) {
            long end = quiet >= 0 ? quiet : (bufAt + len + FRAME - 1) / FRAME;
            if (end - start >= SHORTEST) emit(start, end);
            on = false;
        }
    }

    @Override public boolean empty() { return out.isEmpty(); }

    @Override public SpeechSegment front() { return out.peek(); }

    @Override public void pop() { out.poll(); }

    @Override public long settled() { return on ? start * FRAME : judged; }

    @Override
    public void reset() {
        out.clear();
        len = 0;
        bufAt = winAt = judged = 0;
        on = false;
        quiet = -1;
    }

    @Override public void release() { ort.close(); }

    /** Log-mel 80 dải như WhisperFeatureExtractor: cửa sổ Hann 25 ms, bước 10 ms, thang Slaney, chuẩn hoá theo cả 30 giây. */
    static final class Mel {
        static final int BANDS = 80, FRAMES = 3000;
        private static final int N = 400, HOP = 160, BINS = N / 2 + 1, ODD = 25;
        private final double[] hann = new double[N], cos = new double[N], sin = new double[N];
        private final int[] lo = new int[BANDS], hi = new int[BANDS];
        private final double[][] w = new double[BANDS][];
        private final double[] re = new double[N], im = new double[N], tr = new double[N], ti = new double[N], power = new double[BINS];

        Mel() {
            for (int i = 0; i < N; i++) {
                hann[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / N);
                cos[i] = Math.cos(2 * Math.PI * i / N);
                sin[i] = -Math.sin(2 * Math.PI * i / N);
            }
            double top = mel(RATE / 2.0);
            double[] hz = new double[BANDS + 2];
            for (int i = 0; i < hz.length; i++) hz[i] = hz(top * i / (BANDS + 1));
            for (int b = 0; b < BANDS; b++) {
                double[] v = new double[BINS];
                lo[b] = BINS;
                for (int k = 0; k < BINS; k++) {
                    double f = (double) k * RATE / N;
                    v[k] = Math.max(0, Math.min((f - hz[b]) / (hz[b + 1] - hz[b]), (hz[b + 2] - f) / (hz[b + 2] - hz[b + 1]))) * 2 / (hz[b + 2] - hz[b]);
                    if (v[k] > 0) { lo[b] = Math.min(lo[b], k); hi[b] = k + 1; }
                }
                w[b] = v;
            }
        }

        private static double mel(double f) { return f < 1000 ? 3 * f / 200 : 15 + Math.log(f / 1000) * 27 / Math.log(6.4); }

        private static double hz(double m) { return m < 15 ? 200 * m / 3 : 1000 * Math.exp((m - 15) * Math.log(6.4) / 27); }

        /** [n] mẫu từ x[at], thêm im lặng cho đủ 30 giây; ra [80 dải][3000 khung] nối liền. */
        float[] of(float[] x, int at, int n) {
            float[] o = new float[BANDS * FRAMES];
            double max = -10;
            for (int t = 0; t < FRAMES; t++) {
                for (int i = 0; i < N; i++) {
                    int k = Math.abs(t * HOP - N / 2 + i); // đầu cửa sổ soi gương
                    if (k >= WINDOW) k = 2 * (WINDOW - 1) - k;
                    re[i] = k < n ? x[at + k] * hann[i] : 0;
                    im[i] = 0;
                }
                fft(N, 1, 0);
                for (int k = 0; k < BINS; k++) power[k] = re[k] * re[k] + im[k] * im[k];
                for (int b = 0; b < BANDS; b++) {
                    double s = 0;
                    for (int k = lo[b]; k < hi[b]; k++) s += w[b][k] * power[k];
                    double v = Math.log10(Math.max(s, 1e-10));
                    if (v > max) max = v;
                    o[b * FRAMES + t] = (float) v;
                }
            }
            float floor = (float) (max - 8);
            for (int i = 0; i < o.length; i++) o[i] = (Math.max(o[i], floor) + 4) / 4;
            return o;
        }

        /** Biến đổi Fourier tại chỗ trong re, im [at, at + n): chia đôi 4 lần rồi tính thẳng 25 điểm. [step] = N / n. */
        private void fft(int n, int step, int at) {
            if (n == ODD) {
                for (int k = 0; k < n; k++) {
                    double a = 0, b = 0;
                    for (int i = 0; i < n; i++) {
                        int q = i * k % n * step;
                        a += re[at + i] * cos[q] - im[at + i] * sin[q];
                        b += re[at + i] * sin[q] + im[at + i] * cos[q];
                    }
                    tr[k] = a;
                    ti[k] = b;
                }
                System.arraycopy(tr, 0, re, at, n);
                System.arraycopy(ti, 0, im, at, n);
                return;
            }
            int h = n / 2;
            for (int i = 0; i < h; i++) {
                tr[i] = re[at + 2 * i]; ti[i] = im[at + 2 * i];
                tr[h + i] = re[at + 2 * i + 1]; ti[h + i] = im[at + 2 * i + 1];
            }
            System.arraycopy(tr, 0, re, at, n);
            System.arraycopy(ti, 0, im, at, n);
            fft(h, step * 2, at);
            fft(h, step * 2, at + h);
            for (int k = 0; k < h; k++) {
                double c = cos[k * step], s = sin[k * step], a = re[at + h + k], b = im[at + h + k];
                double x = a * c - b * s, y = a * s + b * c;
                re[at + h + k] = re[at + k] - x;
                im[at + h + k] = im[at + k] - y;
                re[at + k] += x;
                im[at + k] += y;
            }
        }
    }
}
