package app.playerm.subai;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/** Gọi HTTP bỏ được giữa chừng (HANDOFF mục 34): tua phim thì ngắt lời gọi đang chờ, máy chủ thôi làm ngay. */
final class Net {
    private Net() { }

    /** Bị bỏ giữa chừng (tua, đổi phim, đóng): không phải lỗi. */
    static final class Stopped extends IOException {
        /** Những câu của lô đã dịch chắc trước lúc bị bỏ (null = chưa có); null cả mảng = chưa câu nào. */
        final String[] done;

        Stopped() { this(null); }
        Stopped(String[] done) { super("Đã dừng"); this.done = done; }
    }

    static <T> HttpResponse<T> send(HttpClient http, HttpRequest req, HttpResponse.BodyHandler<T> body, BooleanSupplier stop)
            throws IOException, InterruptedException {
        if (stop.getAsBoolean()) throw new Stopped();
        CompletableFuture<HttpResponse<T>> f = http.sendAsync(req, body);
        try {
            while (true) {
                try {
                    return f.get(100, TimeUnit.MILLISECONDS);
                } catch (TimeoutException e) {
                    if (stop.getAsBoolean()) throw new Stopped();
                }
            }
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof IOException) throw (IOException) c;
            throw new IOException(c == null ? e.toString() : c.toString(), c);
        } finally {
            if (!f.isDone()) f.cancel(true); // ngắt kết nối
        }
    }

    /** Ngủ [ms], dậy ngay khi [stop]. */
    static void sleep(long ms, BooleanSupplier stop) throws IOException {
        long until = System.currentTimeMillis() + ms;
        try {
            while (true) {
                if (stop.getAsBoolean()) throw new Stopped();
                long left = until - System.currentTimeMillis();
                if (left <= 0) return;
                Thread.sleep(Math.min(150, left));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Stopped();
        }
    }
}
