package app.playerm.subai;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.PointerByReference;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Chạy một mô hình .onnx bất kỳ bằng chính onnxruntime đi kèm sherpa-onnx, khỏi thêm thư viện. sherpa-onnx chỉ mở được các
 * mô hình nó biết; WhisperSeg thì không, nên gọi thẳng C API qua JNA. Bảng hàm của C API chỉ được nối thêm ở cuối, các số
 * thứ tự dưới đây giữ nguyên từ bản đầu tới giờ (đã so onnxruntime_c_api.h 1.17 và 1.22, HANDOFF mục 54).
 */
final class Ort implements AutoCloseable {
    private static final int ERR_TEXT = 2, CREATE_ENV = 3, CREATE_SESSION = 7, RUN = 9, CREATE_OPTIONS = 10, OPT_LEVEL = 23, OPT_THREADS = 24,
            INPUT_NAME = 36, OUTPUT_NAME = 37, CREATE_TENSOR = 49, TENSOR_DATA = 51, SHAPE_COUNT = 64, SHAPE_OF = 65, CPU_MEMORY = 69,
            ALLOCATOR = 78, FREE_STATUS = 93, FREE_MEMORY = 94, FREE_SESSION = 95, FREE_VALUE = 96, FREE_SHAPE = 99, FREE_OPTIONS = 100;

    private static Pointer api, env;

    private final long[] shape;
    private final Memory in, dims, inNames, outNames, inValues, inName, outName;
    private Pointer session, memory, input;

    private static Pointer fn(int i, Object... args) {
        return Function.getFunction(api.getPointer(8L * i)).invokePointer(args);
    }

    private static void drop(int i, Pointer p) {
        if (p != null) Function.getFunction(api.getPointer(8L * i)).invokeVoid(new Object[]{p});
    }

    private static void ok(Pointer status) throws IOException {
        if (status == null) return;
        Pointer m = fn(ERR_TEXT, status);
        String s = m == null ? "lỗi không rõ" : m.getString(0, "UTF-8");
        drop(FREE_STATUS, status);
        throw new IOException("onnxruntime: " + s);
    }

    private static synchronized void open() throws IOException {
        if (env != null) return;
        Asr.loadNative();
        // Windows 11 có sẵn một onnxruntime.dll khác trong System32: phải mở đúng tệp của mình bằng đường dẫn đủ
        File dir = new File(System.getProperty("sherpa_onnx.native.path", "."));
        File lib = new File(dir, System.mapLibraryName("onnxruntime"));
        if (!lib.isFile()) throw new IOException("không thấy " + lib.getName() + " cạnh sherpa-onnx");
        Pointer base = NativeLibrary.getInstance(lib.getAbsolutePath()).getFunction("OrtGetApiBase").invokePointer(new Object[0]);
        api = Function.getFunction(base.getPointer(0)).invokePointer(new Object[]{17});
        if (api == null) throw new IOException("onnxruntime đi kèm quá cũ");
        PointerByReference p = new PointerByReference();
        ok(fn(CREATE_ENV, 3, "playerm", p));
        env = p.getValue();
    }

    private static Memory text(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        Memory m = new Memory(b.length + 1L);
        m.write(0, b, 0, b.length);
        m.setByte(b.length, (byte) 0);
        return m;
    }

    /** Mô hình có một đầu vào kiểu float cỡ [shape]; lấy đầu ra thứ nhất. */
    Ort(File model, int threads, long... shape) throws IOException {
        open();
        this.shape = shape;
        long n = 1;
        for (long s : shape) n *= s;
        PointerByReference p = new PointerByReference();
        ok(fn(CREATE_OPTIONS, p));
        Pointer o = p.getValue();
        try {
            ok(fn(OPT_THREADS, o, threads));
            ok(fn(OPT_LEVEL, o, 99));
            String path = model.getAbsolutePath();
            Object os = com.sun.jna.Platform.isWindows() ? new WString(path) : path;
            ok(fn(CREATE_SESSION, env, os, o, p));
            session = p.getValue();
        } finally {
            drop(FREE_OPTIONS, o);
        }
        ok(fn(ALLOCATOR, p));
        Pointer alloc = p.getValue(); // của onnxruntime, không trả. Hai tên dưới đây vài chục byte, để tới khi tắt SubAI
        ok(fn(INPUT_NAME, session, 0L, alloc, p));
        inName = text(p.getValue().getString(0, "UTF-8"));
        ok(fn(OUTPUT_NAME, session, 0L, alloc, p));
        outName = text(p.getValue().getString(0, "UTF-8"));
        inNames = new Memory(8);
        inNames.setPointer(0, inName);
        outNames = new Memory(8);
        outNames.setPointer(0, outName);
        in = new Memory(n * 4);
        dims = new Memory(shape.length * 8L);
        dims.write(0, shape, 0, shape.length);
        ok(fn(CPU_MEMORY, 0, 0, p));
        memory = p.getValue();
        ok(fn(CREATE_TENSOR, memory, in, n * 4, dims, (long) shape.length, 1, p));
        input = p.getValue();
        inValues = new Memory(8);
        inValues.setPointer(0, input);
    }

    float[] run(float[] x) throws IOException {
        in.write(0, x, 0, x.length);
        PointerByReference out = new PointerByReference();
        ok(fn(RUN, session, null, inNames, inValues, 1L, outNames, 1L, out));
        Pointer v = out.getValue();
        try {
            PointerByReference p = new PointerByReference();
            ok(fn(SHAPE_OF, v, p));
            Pointer info = p.getValue();
            Memory count = new Memory(8);
            try { ok(fn(SHAPE_COUNT, info, count)); } finally { drop(FREE_SHAPE, info); }
            ok(fn(TENSOR_DATA, v, p));
            return p.getValue().getFloatArray(0, (int) count.getLong(0));
        } finally {
            drop(FREE_VALUE, v);
        }
    }

    @Override
    public void close() {
        drop(FREE_VALUE, input);
        drop(FREE_MEMORY, memory);
        drop(FREE_SESSION, session);
        input = memory = session = null;
    }
}
