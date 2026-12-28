# HANDOFF – PlayerM

Tài liệu bàn giao cho phiên làm việc sau. Bắt đầu 19/12/2026, cập nhật lần cuối 24/12/2026 chiều giờ VN (Claude Duet bàn giao sang Claude chat). **Đọc mục 0 trước**; các mục 6–28 là nhật ký theo thời gian, mục sau mới hơn mục trước.

> Không ghi token, mật khẩu hay khoá nào vào file này hay vào repo. Chỉ ghi **tên** secret.

---

## 0. Bắt đầu ở đây (cập nhật 22/12/2026 sáng — Sơn chuyển từ Claude Duet sang Claude chat)

**Câu mở đầu Sơn dán vào chat mới:** "Anh đang làm app PlayerM cho Windows. Repo PrimoGin/PlayerM (public), nhánh main. Em đọc HANDOFF.md (mục 0 trước) rồi làm tiếp với anh. Nhớ: viết tiếng Việt, bàn với anh trước, chỉ dựng bản khi anh nói build; commit chưa dựng thì thêm [skip ci]. Mã lõi lấy từ repo PrimoGin/readerPM nhánh claude/project-thread-4u05yu." Nếu chat không đọc được repo thì Sơn tải `HANDOFF.md` lên chat.

### 0a. Đang ở đâu
- **Bản mới nhất: build-33** (24/12/2026 14:05 giờ VN, run 51532435215, commit 2f0e612): VLC 3.0.24, hết lỗi không thoát hẳn, bật phụ đề AI thì tắt phụ đề thường (mục 48f, 50). **Sơn chưa thử.** Trước đó: build-32 (24/12, mục 48), build-31 (mục 45, 46).
- **Repo đã PUBLIC từ 23/12/2026** (Sơn đổi): ai cũng đọc được mã, HANDOFF, log và release. Không ghi khoá, mật khẩu, tên phim riêng, địa chỉ NAS thật, thông tin cá nhân vào đây.
- **Chưa dựng, chờ Sơn nói "build" (thành build-34), mục 52 và 54:** 2 lỗi (nhạc ra "The.", ảnh giả HLS dài), 4 tính năng (dừng chờ phụ đề lúc mở phim, link chia sẻ PikPak, tìm phụ đề SubtitleCat, hẹn giờ tắt) và lỗi ô Tìm nhanh không nhận phím. Lúc dựng: đổi mục "Chưa dựng" của CHANGELOG thành build-34, sửa "Viết theo build-33" trong HUONG-DAN.
- **Sơn duyệt mục 51 lúc 15:34 24/12**, đã viết xong, xem mục 52.
- **Ý 1 và 3 của mục 53 (28/12): đã viết và thử bằng mô hình thật, nằm ở nhánh `test`, main chưa có.** Khi Sơn nói "build": gộp `test` vào `main` rồi dựng (mục 54e). Chờ Sơn thử CrispASR trên RTX 2060.
- **Tài liệu cho người dùng (24/12, mục 49):** `CHANGELOG.md` (lịch sử + việc cần cải thiện so với player khác), `HUONG-DAN.md` (mô hình, card, đo tốc độ), `README.md`. **Mỗi lần dựng: chuyển mục "Chưa dựng" của CHANGELOG thành build-N; đổi nút, mô hình thì sửa HUONG-DAN.**
- **Chờ Sơn nghe thử Cohere Nano** rồi mới cho "Tự chọn" dùng (phim Hàn trước).
- **Tạm dừng:** ý 7 "Xem gần đây" (Sơn 22/12 16:11: "tạm dừng để đó"), chưa viết gì.
- **Chờ Sơn chọn (mục 35):** ý 4 chỉ theo chương, ý 5 để sau (mục 35).
- **Sơn chưa thử bản nào từ sau build-24, bắt đầu thử từ build-29** (22/12 16:23). Đã nhờ thử: Hy-MT3 trên RTX 2060 (mở lần đầu / lần hai, giây/câu, tua xa), 4K + phụ đề AI, hộp Kiểu chữ, ảnh xem trước trên phim NAS, PikPak, nhớ chỗ xem dở khi tắt ngang, phim HDR có nhạt màu không, còn tiến trình sót không.
- build-25 (mục 28: bộ nhớ đệm CUDA 4 GB cho Hy-MT3, báo "đang mở"). Workflow tự xoá build-23.
- Bản trước: build-24 (mục 26: sherpa-dml vá đúng chỗ, nghe mặc định CPU, Job Object dọn tiến trình) và build-23 (mục 25: đo tốc độ tiến trình riêng, chọn thư mục mô hình…). Sơn đã thử build-24: card nghe đúng RTX 2060 nhưng CPU vẫn nhanh hơn; SenseVoice, Zipformer, Moonshine văng trên DirectML (tự về CPU) → nghe tiếng để CPU (mục 27).
- **GitHub Releases của repo:** `build-33`, `build-32`, `build-31`, `test-win` (ảnh và kết quả bộ thử, ghi đè mỗi lần) (workflow giữ 3 bản `build-*` mới nhất, tự xoá bản cũ), `sherpa-dml-v2.0.4` (sherpa-onnx DirectML, **vá lần 3**, run 50845214646, 17,7 MB), `ffmpeg-win` (ffmpeg rút gọn, 5,7 MB). Hai release sau không bị tự xoá.

### 0b. Cách dựng (chỉ khi Sơn nói "build")
- Workflow chỉ chạy khi bấm tay (workflow_dispatch), push không tự dựng. Trên GitHub: tab **Actions** → chọn workflow → **Run workflow** (nhánh main). Claude chat không có quyền chạy thì Sơn bấm; phiên có `gh` thì `gh api -X POST repos/PrimoGin/PlayerM/actions/workflows/<tệp>/dispatches -f ref=main`.
- **"Build Windows (PlayerM)"** (`build-windows.yml`, ~5 phút): dựng app, tải release `sherpa-dml-v2.0.4` và `ffmpeg-win` vào bản zip, chạy `SubAI --check`, ra release `build-N` mới. Lần build thường **chỉ cần chạy cái này**.
- **"Dựng sherpa-onnx DirectML (nghe tiếng bằng card)"** (`build-sherpa-dml.yml`, ~20 phút): **chỉ chạy lại khi sửa workflow này hoặc đổi bản sherpa-onnx** (Sơn chốt 21/12). Chạy nó **trước**, đợi xong, kiểm release ghi đúng "PlayerM patch N", rồi mới "Build Windows".
- **"Dựng ffmpeg rút gọn"** (`build-ffmpeg.yml`): chỉ chạy lại khi sửa `tools/ffmpeg` hoặc workflow này.
- Kiểm sau khi dựng: log có dòng "SubAI OK"; release `build-N` có `PlayerM-portable.zip`.
- **"Thử PlayerM trên Windows"** (`test-windows.yml`, ~10 phút, từ build-27): mở bản `build-N` thật trên Windows của GitHub, bấm phím / chuột, chụp màn hình, ra release `test-win`. Đầu vào `tag` = `build-N`, `ai` = `1` nếu thử cả phụ đề AI. Mã thử: `tools/wintest/`. Máy đó 2 nhân, không card, màn hình 1024×768: không thử được card và tốc độ thật.

### 0c. Việc còn mở (chờ Sơn chọn, chưa làm)
1. **Nghe tiếng bằng CUDA** (mục 27): làm được nhưng thêm ~1,2 GB tải (cuDNN 9 ~700 MB, cuFFT ~200 MB, onnxruntime CUDA ~320 MB; dùng chung cublas của gói "Tăng tốc NVIDIA", cudart phải bản 12.8). Em đã đề nghị **để nghe bằng CPU**; chỉ làm (thành gói tải riêng) nếu Sơn cần Qwen3-ASR nhanh.
2. **Nếu Hy-MT3 trên RTX 2060 lần hai vẫn chậm** (mục 27a, cách 3): tự dựng `ggml-cuda.dll` (llama.cpp b12939) với `CMAKE_CUDA_ARCHITECTURES` có `75-real`, đăng release riêng, để hết bước driver dịch mã.
3. **4 ý học từ VoiceStudio** (mục 24, chỉ học cách làm, không chép mã AGPL): tách giọng khỏi nhạc trước khi nghe; lấy phụ đề có sẵn của link YouTube; nhận biết người nói; bảng tên riêng khi dịch. Sơn chưa chọn thứ tự.

### 0d. Máy và tệp của Sơn
- Windows, card **NVIDIA GeForce RTX 2060 6 GB** + **Intel Iris Xe** tích hợp (DXGI: Intel là adapter 0, RTX là 1).
- Dữ liệu app: `%LOCALAPPDATA%\PlayerM` (thư mục ẩn), hoặc `data\` cạnh PlayerM.exe khi bật portable (từ mục 29): `subai.log` (nhật ký SubAI, có dòng "DirectML: …" của sherpa-dml), `llama-server.log` (Hy-MT3), `settings.json`, `card-bad.json`, `cuda-cache\`, `models\` (mặc định; Sơn đổi được trong hộp Mô hình). Sơn gửi các log này khi có lỗi.
- App giải nén chạy tại chỗ (bản portable), ví dụ `C:\Users\Windows\Desktop\PlayerM`.

### 0e. Bản đồ mã (tóm tắt)
- `src/main/kotlin/app/playerm/`: giao diện Compose + VLC (vlcj). `AiSubs.kt` (phụ đề AI phía app), `data/SubAi.kt` (mở/tắt tiến trình SubAI), `data/ProcGuard.kt` (Job Object, dọn tiến trình sót), `data/ModelsMove.kt` (đổi thư mục mô hình), `data/Settings.kt` (`AppDirs`), `ui/AiPanel.kt`, `ui/AiDialogs.kt` (Mô hình, chọn card, Đo tốc độ nghe), `ui/Dialogs.kt` (Cài đặt F5…).
- `src/main/java/app/playerm/subai/`: **SubAI** — tiến trình Java riêng, máy chủ HTTP 127.0.0.1 có mã thông hành: `Server`, `Session` (nghe + dịch), `Asr` (sherpa-onnx), `HyMt` (llama-server), `Gemini`, `Groq`, `OpenAi`, `Models` (+ `src/main/resources/subai/catalog.json`: danh sách gói mô hình tải về), `Bench` (đo tốc độ, mỗi lượt một tiến trình), `CardGuard` (mô hình làm văng card thì về CPU).
- `src/main/java/app/playerm/core/`: lõi lấy từ readerPM (PikPak, NAS SMB, HLS, web, mã hoá DPAPI).
- `.github/workflows/`: `build-windows.yml`, `build-sherpa-dml.yml` (vá `session.cc` của sherpa-onnx để chọn card DirectML theo tên, ghi log), `build-ffmpeg.yml`; `tools/ffmpeg/` (công thức ffmpeg rút gọn).

### 0f. Quy tắc làm việc (tóm tắt mục 1)
- Viết **tiếng Việt**; **bàn với Sơn trước** khi làm; **chỉ dựng khi Sơn nói "build"**; **gom nhiều sửa cho một lần build** (dựng chậm, tốn token).
- Commit chưa dựng thêm `[skip ci]`. Làm tới đâu **ghi HANDOFF tới đó** (mỗi đợt một mục mới, kèm commit, run id).
- **Không ghi khoá API, mật khẩu, token vào tệp**, không bảo Sơn gửi khoá trong chat (khoá Gemini / Groq Sơn tự nhập trong app).
- Mã lõi lấy từ repo `PrimoGin/readerPM` nhánh `claude/project-thread-4u05yu`.
- Mục 15: bài học HLS đầu giả, đọc trước tiếng HLS, phát file đang tải dở — đọc khi làm phát link web / HLS / torrent.

---

## 1. Quy tắc làm việc với Sơn (quan trọng nhất)

- **Viết tiếng Việt.** Sơn gọi tắt, ví dụ "làm từ 1-5", "BUILD".
- **Bàn trước mọi câu hỏi, chỉ dựng khi Sơn nói "build"/"BUILD".** Thay đổi lớn về giao diện thì dựng minh hoạ HTML cho Sơn xem trước.
- **Làm tới đâu ghi HANDOFF tới đó** (Sơn dặn 19/12: để phiên sau đọc HANDOFF, không tốn token đọc lại chat). Mỗi đợt việc một mục, kèm commit và run id khi dựng.
- Commit chưa muốn dựng: thêm `[skip ci]`.
- Mỗi bản chỉ xác nhận được là **dựng thành công**; Sơn chạy thử trên máy Windows của anh. Báo kết quả luôn nói rõ "chưa thử trên máy".
- Không ghi token, mật khẩu, khoá API vào file. Không hỏi Sơn gửi khoá vào chat (khoá Gemini Sơn tự nhập trong app).
- Sơn dùng iPhone để xem chat và GitHub; minh hoạ HTML phải xem được trên điện thoại.

---

## 2. PlayerM là gì (Sơn chốt 19/12/2026 12:29–12:37)

Trình phát video cho **máy tính Windows** của Sơn, tách từ app Android **readerPM** (repo `PrimoGin/readerPM`). Chỉ là trình phát, không làm lại cả app. Ba việc chính:
1. **Phụ đề AI theo các mô hình** như readerPM: SenseVoice, Parakeet Ultra, Zipformer tiếng Việt; dịch bằng Gemini hoặc Hy-MT3; dịch phụ đề có sẵn.
2. **Phát phim từ NAS qua SMB** (NAS nhà của Sơn chạy OpenMediaVault; có địa chỉ nhà và Tailscale như bản điện thoại).
3. **Phát phim PikPak**, đăng nhập bằng một ô nhỏ trong menu **Sửa** của trình phát.

Tên app: **PlayerM**. Repo riêng (Sơn chọn tách, không để chung readerPM).

---

## 3. Minh hoạ giao diện đã gửi Sơn (19/12/2026)

Màu bộ Kỳ lân của readerPM (nền `#15122B`, mặt `#211D40`/`#2E2955`, chữ `#FFF4FA`, nhấn `#E6468E`, nhấn phụ `#B98AE0`); icon Uicons của Flaticon (phải ghi nguồn trong mục Giới thiệu như readerPM).
- **Cửa sổ chính:** thanh menu Tệp / Sửa / Phát / Phụ đề / Xem / Trợ giúp. Trái: thư viện 3 tab **Trên máy / PikPak / NAS**, ô tìm, đường dẫn, danh sách thư mục/phim (ảnh nhỏ, thời lượng, dung lượng, "đang xem"), dưới cùng tài khoản PikPak. Phải: phim, góc trên có chip "Phụ đề AI · Parakeet · nghe tiếng Anh · dịch Gemini", phụ đề giữa dưới. Thanh điều khiển: tua lùi/tới 10 s, phát/dừng, thời gian, âm lượng, tốc độ, bản tiếng, CC (phụ đề thường), nút AI, danh sách phát, toàn màn hình.
- **Menu Sửa:** Tài khoản PikPak… · Thêm NAS (SMB)… · Thư mục trên máy… · Phụ đề AI và mô hình… · Khoá Gemini… · Cài đặt (Ctrl+,).
- **Hộp thoại Đăng nhập PikPak:** email hoặc số điện thoại, mật khẩu, Huỷ / Đăng nhập; ghi chú lưu mã hoá bằng Windows (DPAPI).
- **Hộp thoại Thêm NAS (SMB):** tên, địa chỉ ở nhà, địa chỉ Tailscale, thư mục chia sẻ, cổng 445, tên đăng nhập, mật khẩu, chọn đường vào Tự chọn / Wifi nhà / Tailscale, dòng kết quả "Kết nối được qua wifi nhà · còn trống …", Thử kết nối / Lưu.
- **Menu AI:** Tắt · Phụ đề AI của PikPak · (Trên máy) Phim tiếng Việt · Phụ đề tiếng gốc · Dịch sang Việt · Dịch sang Anh · Dịch phụ đề có sẵn · Nghe lại bằng Parakeet · (Bộ dịch) Gemini / Hy-MT3 trên máy.
- **Phím tắt dự kiến:** Space phát/dừng, ←/→ tua 10 s, ↑/↓ âm lượng, F toàn màn, A bật/tắt phụ đề AI, Tab ẩn/hiện thư viện.

---

## 4. Kế hoạch kỹ thuật (em đề xuất 19/12, Sơn đồng ý hướng, chưa chốt chi tiết)

**Nền:** Java 17+ (hoặc Kotlin), để dùng lại mã lõi Java của readerPM.
- **Giao diện: ĐÃ CHỌN Compose for Desktop (Kotlin)** (Sơn chọn 19/12/2026).
- **Phát phim:** libVLC qua **vlcj** (phát mọi định dạng, như VLC trong readerPM). Phát PikPak bằng link tải trực tiếp; SMB qua máy chủ HTTP nội bộ 127.0.0.1 đọc bằng smbj (readerPM làm y vậy cho VLC/ExoPlayer) hoặc `smb://` của VLC.
- **Lấy tiếng phim cho AI:** readerPM dùng MediaExtractor/MediaCodec của Android (`AudioAhead`). Bản máy tính thay bằng **ffmpeg** (đọc file/link, ra PCM 16 kHz mono; giữ cách lấy kênh giữa cho 5.1 bằng bộ lọc `pan`).
- **Nhận giọng:** sherpa-onnx bản Java cho Windows x64 (release GitHub của k2-fsa có jar + `sherpa-onnx-jni.dll`, `onnxruntime.dll`). Mô hình y như readerPM.
- **Dịch trên máy:** llama.cpp dựng cho Windows x64 (AVX2), JNI như `ci/llama-jni/` của readerPM (tag llama.cpp b12939, API `llama_batch_ext_*` + `llama_process`).
- **Lưu mật khẩu:** Windows DPAPI (qua JNA `Crypt32Util`), thay `Secret` (Android Keystore).
- **Đóng gói:** `jpackage` ra bộ cài `.exe`/`.msi`, kèm sẵn Java và VLC (~150–200 MB). Dựng bằng GitHub Actions `windows-latest`.
- **Nơi đăng bản dựng: ĐÃ CHỌN (a)** release trong chính repo PlayerM (Sơn đăng nhập GitHub mới tải được). Phương án (b) tag riêng (vd. `playerm`) trên repo public `readerPM-Public-APK`; cách (b) cần thêm secret `PUBLIC_REPO_TOKEN` vào repo PlayerM (token fine-grained "PikPak public release" của Sơn chỉ có quyền repo public đó, Sơn phải tự dán lại token vào secret của repo này; không xem lại được token, nếu mất thì regenerate rồi dán lại vào **cả hai** repo).
- **Mô hình AI:** tải từ release `asr-models` / `mt-models` trên `PrimoGin/readerPM-Public-APK` (repo public, tải không cần token), y như readerPM. Thư mục trên máy: gợi ý `%LOCALAPPDATA%\PlayerM\models\<sensevoice|vi|parakeet|mt>`.

**Mã lõi lấy từ readerPM** (`app/src/main/java/com/sonhoang/pikpakreader/`, nhánh `claude/project-thread-4u05yu`; số trong ngoặc là số dòng / số import android):
- Dùng gần như nguyên: `PikPakApi` (965/0), `NasFs` (386/0).
- Sửa ít: `Nas` (159/1), `Gemini` (460/2), `LocalMt` (326/1), `ModelPack` (373/3), `SubFile` (374/2), `Ffmpeg` (318/1), `SubEngine` (25/1), `LocalSubs` (81/2).
- Viết lại phần dính Android: `AutoSub` (1429/8: Handler/main thread, Context, prefs → thay bằng executor + file cấu hình), `AudioAhead` (354/6: thay bằng ffmpeg), `AiSubtitle` (454/7, phụ đề AI của PikPak), `Secret` (DPAPI), `AutoSubUi` (giao diện mới).
- Chi tiết cách các phần này chạy: HANDOFF.md của readerPM, mục 15j–15q (phụ đề AI) và mục 4 (kiến trúc).

**Giai đoạn (mỗi giai đoạn dựng ra bản dùng được):**
1. Cửa sổ + trình phát vlcj (mở file trên máy, tua, âm lượng, tốc độ, bản tiếng, phụ đề thường, toàn màn) + menu Sửa: đăng nhập PikPak, thêm NAS SMB + thư viện 3 tab duyệt thư mục và phát. Đóng gói `.exe`, CI Windows.
2. Phụ đề AI trên máy: SenseVoice, Parakeet Ultra, Zipformer, tự chọn mô hình, Nghe lại bằng Parakeet, lưu `.srt`; trang tải/xoá mô hình.
3. Dịch: Gemini (khoá Sơn tự nhập), Hy-MT3 trên máy, dịch phụ đề có sẵn; phụ đề AI của PikPak.

**Giới hạn cần nói với Sơn:** em (Claude) dựng và chạy thử được trên Linux trong sandbox; bản Windows chỉ biết dựng thành công, Sơn phải chạy thử. Phụ đề AI chạy bằng CPU máy tính.

---

## 5. Việc chờ Sơn (cũ, 19/12 — xem mục 0c)

1. Góp ý minh hoạ giao diện (nếu có).
2. Nói "build" khi muốn dựng giai đoạn 1. Giai đoạn 1 chưa bắt đầu viết mã: Sơn chọn chờ chốt thêm.

---

## 6. Nhật ký

- **19/12/2026 12:37:** Sơn tạo repo `PrimoGin/PlayerM` (private, có README). Em thêm HANDOFF này. Chưa có mã, chưa có CI. readerPM HANDOFF mục 16 trỏ sang đây.
- **19/12/2026 (sau đó):** Sơn chọn Compose for Desktop (Kotlin), đăng bản dựng ở release trong repo PlayerM, và chờ chốt thêm trước khi viết mã giai đoạn 1. Chưa có mã.
- **19/12/2026 (giai đoạn 1 bắt đầu):** Sơn bảo làm bản Windows trước. Em thêm khung Compose for Desktop: `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `src/main/kotlin/app/playerm/Main.kt` (cửa sổ, menu Tệp/Sửa/Phát/Phụ đề/Xem/Trợ giúp đặt tên như minh hoạ, màu bộ Kỳ lân; chưa có trình phát). Chưa biên dịch được trong sandbox vì không tải được plugin Gradle; cần kiểm tra khi có CI hoặc máy Sơn. Chưa có Gradle wrapper.
- **19/12/2026 (giai đoạn 1, đợt 2):** Chép lõi từ readerPM (nhánh `claude/project-thread-4u05yu`, commit `6af62bf`) vào `src/main/java/app/playerm/core/`: `PikPakApi` (nguyên văn, đổi package), `NasFs` (bỏ `android.net.Uri` và `XmlPullParser`: đổi sang `URLEncoder`/`URI` và DOM), `Nas` (lưu danh sách NAS vào `%LOCALAPPDATA%\PlayerM\nas.json`, bỏ `Context`), `Secret` (mã hoá DPAPI qua JNA `Crypt32Util`, thay Android Keystore; lỗi mã hoá thì trả về chuỗi rỗng, không lưu mật khẩu dạng rõ). Thêm dependency trong `build.gradle.kts`: org.json, smbj, commons-net, okhttp, bouncycastle, jna-platform. Chưa biên dịch được (không tải được plugin Gradle trong sandbox); mới kiểm tra cú pháp bằng javac. Còn lại giai đoạn 1: trình phát vlcj, UI thư viện 3 tab, hộp thoại PikPak/NAS, và nối vào menu.
- **19/12/2026 (CI Windows):** Sandbox không tải được plugin Gradle (plugins.gradle.org bị chặn). Thêm `.github/workflows/build-windows.yml`: chỉ chạy khi bấm tay (`workflow_dispatch`), windows-latest, JDK 17, Gradle 8.10, `gradle packageExe packageMsi`, tải artifact `PlayerM-windows`. Chưa chạy lần nào; chạy khi Sơn nói "build".
- **19/12/2026 (lần dựng đầu tiên):** Run `50451517729`: lỗi biên dịch (import Menu/Item sai), đã sửa (`982fa39`). Run `50451750686`: lỗi mã hoá javac (Windows-1252), đã ép UTF-8 (`de442fa`). Run `50452132176`: **BUILD SUCCESSFUL** (`packageExe`, `packageMsi`), nhưng không tải được artifact vì hết hạn mức lưu artifact của tài khoản GitHub. Cần giải phóng bộ nhớ artifact hoặc chờ hệ thống tính lại (6–12 giờ), rồi chạy lại.
- **19/12/2026 (đổi nơi tải bản dựng):** Hạn mức artifact vẫn chặn upload, nên workflow đăng file `.exe`/`.msi` lên **GitHub Release** (pre-release, tag `build-<số run>`, repo private) thay cho upload-artifact. Sơn đồng ý.
- **19/12/2026 (trình phát, chưa dựng):** Sơn chọn: làm trình phát trước, thư viện sau; có NAS (SMB, WebDAV, FTP); VLC đóng gói sẵn trong bộ cài. Thêm `player/`: `VlcSetup` (trỏ JNA tới `resources/vlc` nếu có), `VideoPlayer` (bọc vlcj `EmbeddedMediaPlayerComponent`), `PlayerScreen` (mở video, phát/dừng, tua ±10 s, thanh tiến trình, âm lượng, tốc độ). Menu Tệp > Mở video… mở hộp chọn file. Workflow tải VLC 3.0.21 (win64) vào `build/vlc-staging/vlc`; đường dẫn tải chưa kiểm chứng, CI sẽ xác nhận. Chưa biên dịch; chờ Sơn nói "build".
- **19/12/2026 (lỗi "Failed to launch JVM"):** Bản cài ở `D:\1`: `runtime\bin\server\jvm.dll` và `runtime\lib\modules` đều có. Runtime đóng gói không có `java.exe` (bình thường). Bản dựng này bật `includeAllModules = true` và `windows { console = true }` để thấy thông báo lỗi thật. Chờ Sơn chạy `PlayerM.exe` từ Command Prompt và gửi thông báo.
- **19/12/2026 (phát video được):** Sơn chép VLC thủ công vào `app\resources\vlc` và video đã chạy. Đã sửa đóng gói: `bundleVlc` copy `build/vlc-staging/vlc` vào `app/resources/vlc` của app image (`createDistributable`), tắt console, nén `PlayerM-portable.zip` (giải nén rồi chạy `PlayerM.exe`). Giao diện trình phát đã chỉnh màu bộ Kỳ lân, thanh tiêu đề, thanh điều khiển. Còn thiếu: thư viện 3 tab, hộp thoại PikPak/NAS, và giao diện đầy đủ như minh hoạ.
- **19/12/2026 (dọn bản cũ):** Sơn yêu cầu giữ 3 bản dựng mới nhất (build-N, N lớn nhất), xoá phần còn lại. Workflow có bước tự xoá sau mỗi lần dựng. Sơn đã xoá tay các bản cũ; hiện chỉ còn `build-9`.

---

## 7. Đợt 1 (cột mốc A, B, C) — viết 19/12/2026, chưa dựng

Sơn duyệt minh hoạ giao diện (artifact "PlayerM — minh hoạ giao diện") và đổi sang Opus 5.5. Phụ đề AI để đợt 2.

**Cấu trúc mã (`src/main/kotlin/app/playerm/`):**
- `Main.kt`: cửa sổ, menu (Tệp / Sửa / Phát / Phụ đề / Xem / Trợ giúp), phím tắt (Space, ←/→, ↑/↓, F, A, Tab, Esc, Ctrl+O), nhấp đúp video = toàn màn. Popup Swing đặt heavyweight để menu không bị khung VLC che. Giao diện Swing theo Windows.
- `AppState.kt`: trạng thái (tab, ngăn xếp thư mục mỗi tab, cache danh sách, trạng thái phát). `Actions.kt`: thao tác chung (phát, lưu vị trí xem dở, âm lượng, tốc độ, CC, mở file/thư mục, nạp .srt).
- `data/`: `Settings` (settings.json ở `%LOCALAPPDATA%\PlayerM`: thư mục, âm lượng, mô hình AI, khoá Gemini mã hoá, vị trí xem dở tối đa 300 mục), `PikPakStore` (cả file `pikpak.dat` mã hoá DPAPI), `Sources` (`LocalSource`, `NasSource`, `PikPakSource`, `Entry`), `StreamServer` (HTTP 127.0.0.1 có Range để VLC phát file NAS SMB/WebDAV/FTP), `Util`.
- `player/VideoPlayer.kt`: vlcj, cập nhật thời gian bằng sự kiện (bỏ vòng lặp 250 ms), bật/tắt phụ đề thường, nạp .srt.
- `ui/`: `Theme` (màu Kỳ lân, PmButton, PmField), `LibraryPanel` (3 tab, tìm, đường dẫn, làm mới, nhãn "đang xem" và "xem dở"), `PlayerPane` (thanh tên + chip AI, khung VLC, điều khiển), `Dialogs` (PikPak, NAS, thư mục, mô hình AI, khoá Gemini, thông tin; mỗi hộp thoại là cửa sổ riêng vì khung VLC che giao diện vẽ đè).
- Lõi: `NasFs.forget` thành public; câu báo lỗi NAS đổi "điện thoại" thành "máy tính".

**Quyết định kỹ thuật:**
- Khung VLC là native nên giao diện Compose không vẽ đè lên được: chip AI đặt ở thanh trên video, hộp thoại là cửa sổ riêng. Phụ đề AI (đợt 2) sẽ hiện dưới video trước.
- Vị trí xem dở: lưu khi đổi phim/thoát nếu đã xem >15 s và còn >60 s; mở lại dùng `:start-time`.
- PikPak đăng nhập: email/SĐT + mật khẩu (có thể nhớ, mã hoá). Nếu PikPak đòi captcha: mở trang xác minh trong trình duyệt, Sơn dán địa chỉ có `captcha_token=`; hoặc đăng nhập bằng refresh token. Phần captcha chưa thử thực tế.
- Phát PikPak: link file gốc nếu có, không thì link media; gửi kèm User-Agent trình duyệt.
- Sandbox không biên dịch được (plugins.gradle.org, Maven Central, Google đều bị chặn): chỉ CI kiểm tra được.

**Chưa có:** phụ đề AI (đợt 2), ảnh thu nhỏ, tự phát tập tiếp theo, bộ cài .msi (đang dùng zip portable).

## 8. Vẽ video trong Compose (cách 3) — 19/12/2026, chưa dựng

Sơn hỏi cách vẽ giao diện đè lên video. Em tìm phương án khác VLC: mpv (libmpv, binding Kotlin mpv-kmp còn mới) và ComposeMediaPlayer (Media Foundation, nhẹ nhưng MKV chỉ hỗ trợ một phần, không có AVI). Sơn chọn **giữ VLC, đổi cách vẽ**; mpv có thể thử sau đợt 2 trên nhánh riêng.
- `VideoPlayer(direct)`: mặc định `direct = true`: `MediaPlayerFactory` + `CallbackVideoSurface` (RV32 = BGRA), VLC trả khung hình, chép vào Skia `Bitmap` (dưới `frameLock`), Compose vẽ bằng `Canvas` giữ tỉ lệ. `direct = false` là cách cũ (`EmbeddedMediaPlayerComponent` + `SwingPanel`).
- Chọn ở Sửa > Cài đặt… (`settings.json` khoá `render`: `direct`/`native`), mở lại app để áp dụng.
- Cách vẽ trực tiếp có: chip AI đè góc trên trái, thông báo nổi, chỗ phụ đề AI (`app.subLine1/2`, đợt 2), menu AI nổi trên video, nhấp đúp = toàn màn, toàn màn thì thanh điều khiển nổi và tự ẩn sau 3 s.
- Hạn chế: chưa xét tỉ lệ điểm ảnh không vuông (phim anamorphic có thể bị méo); mỗi khung hình chép vài lần trong bộ nhớ (1080p ổn, 4K nên dùng cách native).
- **Sau build-12 (Sơn thử: video chạy):** sửa theo phản hồi: thanh tiêu đề Windows tối (DWM, `ui/WindowChrome.kt`), menu tối vẽ bằng Compose khi vẽ trực tiếp (`ui/MenuBar.kt`, danh sách menu dùng chung với menu Swing của cách native), toàn màn hình ở cách vẽ trực tiếp là cửa sổ riêng không viền (cửa sổ chính tạm ẩn), bắt rê/nhấn chuột ở lượt Initial trên cả khung video để lớp phủ chắc chắn hiện lại, ẩn con trỏ khi lớp phủ ẩn. Ctrl+O xử lý trong phím tắt.

## 9. Giao diện kiểu PotPlayer + Lucian UX/UI — 19/12/2026, chưa dựng

Sơn chọn: thanh tiêu đề tự vẽ kiểu PotPlayer, menu gộp vào nút "PlayerM ▾"; thanh điều khiển toàn màn có hoạt ảnh trượt lên/xuống; dùng các phần tử Lucian UX/UI (lucianlabs.dev/uxui-prompt, MIT, ghi giấy phép ở đầu mỗi file Compose đã chuyển):
- `ui/TitleBar.kt`: cửa sổ không viền (chỉ ở cách vẽ trực tiếp). `WindowCtl` tự phóng to vừa vùng làm việc (không che thanh tác vụ), thu nhỏ, ghim (luôn trên cùng). Kéo thanh để di chuyển, nhấp đúp để phóng to, kéo khi đang phóng to thì trả kích thước cũ. `ResizeEdges`: mép 5 dp, góc 12 dp, tối thiểu 820×520. Mất Snap Layouts của Windows 11.
- `ui/MenuBar.kt` (#475 Morphing popover): `MorphPopover`/`MorphItem` (bảng nở .5 s lò xo, mục nổi lên 45 ms mỗi mục), menu hai tầng "PlayerM ▾" và menu nút AI.
- `ui/PillTabs.kt` (#039): viên hồng trượt giữa 3 tab; các hàng thư viện trượt vào theo hướng (`AppState.navDir`, `listGen`).
- `ui/LibraryStates.kt` (#439 khung xương lấp lánh khi tải; #090 phích cắm khi NAS/PikPak mất kết nối, tự thử lại sau 5/10/20/40/60 s theo `AppState.fails`).
- `ui/Toasts.kt` (#435): thông báo nổi chồng tối đa 3, thanh thời gian, rê chuột thì xoè ra và dừng đếm; âm lượng sửa thông báo đang có. `AppState.status = "…"` vẫn dùng được (tự đẩy thông báo).
- `ui/BubbleSlider.kt` (#017): thanh tua (rê chuột xem trước thời điểm) và âm lượng có bong bóng nghiêng theo tốc độ kéo.
- `ui/Motion.kt`: đường cong `UxEase`, `UxSpring`… lấy từ token Lucian.
- Cách vẽ native giữ như cũ (khung Windows tối, menu Swing).
- **Sau build-14 (Sơn thử):** thanh tiêu đề, menu, viên tab, khung xương, phích cắm, trượt điều khiển đều ổn. Sửa: bỏ hẳn nút ghim (Sơn ít dùng); bong bóng thanh trượt bị cắt chữ (đo kích thước thật bằng `wrapContentSize(unbounded)`); thông báo đổi từ #435 sang **#459 Dynamic Island** (`ui/Island.kt`): một viên thuốc đen giữa phía trên video, co giãn theo chữ, tự ẩn sau 2,5 s (lỗi 5 s), không xếp chồng, không thanh thời gian; âm lượng có vạch nhỏ chạy theo. `AppState.island`/`notify()`.

## 10. Menu kiểu PotPlayer, danh sách tách riêng, tính năng phát mới — 19/12/2026, chưa dựng

Sơn chọn (sau khi xem menu và cửa sổ danh sách của PotPlayer):
- **Danh sách tách riêng, dính cạnh phải** (`Dock` trong `Main.kt`): cửa sổ "Danh sách" không viền, có thanh kéo, nút Gắn lại và Ẩn. Dính vào cạnh phải cửa sổ chính và đi theo khi cửa sổ chính di chuyển/đổi cỡ; kéo đi thì tách, thả gần cạnh (< 28 px) thì dính lại. Lưu `libDetached`, `libDocked` trong settings. Ẩn khi cửa sổ chính thu nhỏ hoặc toàn màn hình.
- **Menu kiểu PotPlayer** (`buildMenu` trong `Main.kt`, `ui/ContextMenu.kt` = Lucian #038): một cột, nhóm Phát / Phụ đề / Video / Âm thanh có menu con mở bên cạnh dòng, phím tắt căn phải, dấu ✓. Mở từ nút "PlayerM ▾" và **chuột phải lên video**. Menu dựng lại mỗi lần mở (dấu chọn, danh sách track luôn đúng). Cách vẽ native: cùng menu nhưng là menu Swing "PlayerM".
- **Tính năng phát mới**: tập trước/sau (PgUp/PgDn, theo thứ tự đang hiện trong thư viện hoặc cùng thư mục khi mở file), tự phát tập kế, lặp lại (tắt / một video / cả danh sách), chọn tốc độ, chọn track phụ đề, chọn track âm thanh, tắt tiếng (M), tỉ lệ khung hình (tự động/16:9/4:3/21:9/kéo giãn; cách vẽ trực tiếp tự vẽ theo tỉ lệ), đóng video, Enter = toàn màn hình.
- **Lucian thêm**: #076 chú thích trượt (`ui/Tooltip.kt`, `Modifier.tip()`, nút thanh tiêu đề và thanh điều khiển); #317 sắp xếp Tên/Ngày/Dung lượng, bấm lại để đảo chiều, hàng bay về chỗ (`animateItem`); #046 tìm nhanh Ctrl+K (`ui/Palette.kt`): tìm lệnh menu và phim trong thư mục đang mở, gõ không dấu vẫn khớp, ↑↓ Enter Esc.
- Lõi: `NasFs.Item.mtime`, `PikPakApi.PFile.mtime` (ngày sửa, để sắp xếp theo ngày).

---

## 11. Trạng thái cuối ngày 19/12/2026 (cũ — xem mục 0)

- **Bản mới nhất: `build-15`** (`PlayerM-portable.zip`, có sẵn VLC 3.0.21): https://github.com/PrimoGin/PlayerM/releases/tag/build-15. Dựng thành công nhưng **Sơn chưa thử** các phần của mục 10 (menu PotPlayer + chuột phải, danh sách tách dính cạnh, tập trước/sau, lặp lại, track phụ đề/âm thanh, tỉ lệ, tắt tiếng, chú thích, sắp xếp, Ctrl+K). Lần sau hỏi Sơn kết quả thử build-15 trước.
- Đã thử và ổn (build-14): thanh tiêu đề PotPlayer, menu nở, viên tab trượt, khung xương, phích cắm NAS, thanh điều khiển trượt lên/xuống. Thông báo đã đổi sang Dynamic Island (build-15, chưa thử).
- Release: workflow giữ 3 bản `build-*` mới nhất. Lần dựng chỉ chạy khi Sơn nói "build"; commit chưa dựng thêm `[skip ci]`.
- Phần tử Lucian đã dùng: #039, #439, #090, #017, #475, #459, #038, #076, #317, #046 (ghi giấy phép MIT ở đầu file). #435 đã bỏ. CLI: skill `lucian-uxui` (`search`, `get`).

## 12. Chuẩn bị đợt 2 — phụ đề AI (cột mốc D) — đã bàn, đã viết mã (xem mục 13)

Kế hoạch kỹ thuật có sẵn ở mục 5–6 phía trên (ffmpeg lấy tiếng, sherpa-onnx Java + DLL cho nhận giọng, llama.cpp JNI cho Hy-MT3, mô hình tải từ `readerPM-Public-APK`, các file readerPM cần chép/viết lại). Giao diện đã có chỗ: `AppState.aiOn/asrModel/subLine1/subLine2`, `SubtitleOverlay` trong `PlayerPane` (2 dòng: gốc + dịch, đè lên hình), chip AI, menu AI, hộp thoại Mô hình và Khoá Gemini (khoá lưu `settings.json` khoá `gemini`, DPAPI).

**Câu cần bàn với Sơn trước khi viết mã:**
1. Chia nhỏ: D1 nhận giọng trên máy + lưu `.srt` → D2 dịch (Gemini, Hy-MT3, dịch phụ đề có sẵn) → D3 phụ đề AI của PikPak? Hay gộp?
2. Mô hình: tải khi dùng lần đầu (có thanh tiến trình) hay có trang quản lý tải/xoá riêng? Dung lượng mỗi mô hình (SenseVoice, Parakeet, Zipformer, Hy-MT3) cần nêu rõ.
3. Đóng gói: ffmpeg.exe (~80–100 MB) và sherpa-onnx/onnxruntime DLL đóng sẵn trong zip (zip lớn hơn nhiều) hay tải về khi bật AI lần đầu?
4. Cách chạy: "đi trước" vài phút như readerPM (`AudioAhead`) hay nghe cả phim trước rồi mới phát? Khi tua xa thì sao?
5. Phim trên NAS/PikPak: ffmpeg đọc qua `StreamServer`/link PikPak (tốn băng thông thêm một luồng).
6. Hiển thị: cỡ chữ, vị trí, có hiện dòng gốc khi đã dịch không.
7. Rủi ro: CPU máy Sơn (Parakeet nặng); DirectML/GPU của onnxruntime có thể thử sau; llama.cpp JNI dựng trên CI Windows là phần dễ vỡ nhất → làm cuối.
8. Kiểm thử: em chạy thử được nhận giọng trên Linux trong sandbox (nếu tải được mô hình); bản Windows chỉ CI dựng, Sơn chạy thử.

**Sơn đã chốt (19/12/2026, 20:20):**
1. **Gộp một lần**: nhận giọng + dịch (Gemini, Hy-MT3) + dịch phụ đề có sẵn + phụ đề AI của PikPak. Sai đâu sửa đó.
2. **Trang quản lý mô hình** để tải và xoá (dung lượng từng mô hình, tiến trình tải).
3. **Đóng gói sẵn trong zip**: ffmpeg, sherpa-onnx (jar + DLL Windows x64), onnxruntime, `llama-server.exe`.
4. **Nghe đi trước 10–15 phút**. **Tua xa: cách A + tuỳ chọn**: mặc định nghe lại từ chỗ mới (hủy phần đi trước cũ, giữ các đoạn đã nghe xong theo phim để tua lui/xem lại không nghe lại), phụ đề đuổi kịp sau vài giây; có tuỳ chọn "Dừng chờ phụ đề khi tua" (cách B: tạm dừng phim tới khi có câu đầu).
5. **Hiển thị mặc định: hai dòng, gốc trên (trắng), dịch dưới (nhỏ, tím)**; đổi được trong menu (dịch trên/gốc dưới, chỉ bản dịch, chỉ gốc).
- **Hy-MT3 trên Windows: dùng `llama-server.exe` có sẵn của llama.cpp** (chạy nền, gọi HTTP 127.0.0.1), KHÔNG tự dựng JNI. Cần kiểm tra bản llama.cpp mới đọc được mô hình Hy-MT3 (readerPM dùng tag b12939).
- Máy Sơn: có card đồ hoạ rời (loại chưa báo), từng chạy được các mô hình giọng nói. Khi biết loại card: cân nhắc bản llama-server Vulkan/CUDA và onnxruntime DirectML.


## 13. Đợt 2 — phụ đề AI (19/12/2026 tối), ĐÃ DỰNG build-17, CHƯA THỬ

Sơn chốt thêm (19/12): **SubAI là chương trình riêng, nói chuyện với PlayerM qua localhost**; "extension" gồm cả **gói mô hình mô tả bằng file .json** và **kết nối máy chủ AI có sẵn trên máy** (Ollama, LM Studio, llama-server, whisper server; chuẩn OpenAI). Sơn bỏ qua câu "máy anh đang cài máy chủ AI nào".

**SubAI** (`src/main/java/app/playerm/subai/`, Java thuần, không thư viện ngoài trừ API Java của sherpa-onnx):
- `Server` — HTTP trên 127.0.0.1 cổng ngẫu nhiên, in `SUBAI <cổng> <mã>` ra stdout, mọi yêu cầu cần header `X-SubAI-Token`. `--watch-stdin`: PlayerM đóng thì tự tắt. `--check`: tự kiểm (CI dùng). Đường dẫn: `/health`, `/models` (+`/download /cancel /delete /addPack /removePack`), `/connections` (+`/test`), `/gemini/check`, `/probe?url=`, `/session`, `/session/position`, `/session/cues?id=&pos=&from=&to=&seek=1`, `/session/close`. Phiên không được hỏi tới 2 phút thì tự đóng.
- `Models` + `src/main/resources/subai/catalog.json` — gói có sẵn: silero-vad (ẩn), sensevoice, parakeet, zipformer-vi, hy-mt3 (URL, cỡ, sha256 chép y readerPM ModelPack, tải từ `readerPM-Public-APK`). Gói người dùng: file .json đặt ở `%LOCALAPPDATA%\PlayerM\models\packs` (trang quản lý có nút "Thêm gói từ file .json…"). Tải nối tiếp (Range), giải nén gz, kiểm sha256, thử lại 5 lần.
- `Audio` — ffmpeg dò track (`probe`) và đọc tiếng 16 kHz mono (5.1: lấy kênh giữa là chính). `Asr` — sherpa-onnx (sensevoice / transducer / nemo_transducer dựng theo thông số gói), Silero VAD, máy chủ AI (`/v1/audio/transcriptions`). `Session` — chuyển từ readerPM AutoSub: bỏ phiếu ngôn ngữ, tự chuyển Parakeet khi phim nói tiếng châu Âu và đã tải Parakeet, tách câu, giữ đoạn đã nghe, tua xa = đọc lại từ chỗ mới, đọc tới cuối thì quay lại lấp chỗ trống, bộ nhớ đệm `%LOCALAPPDATA%\PlayerM\cache\<sha1>.json`, nghe/dịch xong cả phim thì lưu `.srt` cạnh phim (không ghi được thì `%LOCALAPPDATA%\PlayerM\subs`). Đọc trước: phim trên máy và NAS không giới hạn, PikPak 15 phút.
- Dịch: `Gemini` (chuỗi mô hình miễn phí như readerPM, đếm lượt theo ngày giờ Thái Bình Dương, `gemini.json`; khoá PlayerM gửi theo phiên), `HyMt` (chạy `llama-server` nền, bản Vulkan trước rồi CPU, `-ngl 99`, lời nhắc Hy-MT y readerPM, gọi `/tokenize` + `/completion`, rảnh 2 phút thì tắt), `OpenAi.Translator` (`/v1/chat/completions`). `SubFile` đọc SRT/VTT/ASS, lấy phụ đề chữ trong phim bằng ffmpeg. `PikPakLive` — websocket Phụ đề AI của PikPak (PlayerM gửi node + token), gửi tiếng đi trước hình tối đa 20 giây.

**Đã chạy thử trên Linux trong sandbox (19/12, 22:37–22:55)** với clip tiếng Anh 50 giây tự tạo: tải SenseVoice + Silero qua SubAI (kiểm sha256 ok), nghe đúng 13 câu, tự khoá tiếng Anh; tải Hy-MT3 (1,35 GB) và dịch sang tiếng Việt bằng `llama-server` b12939 bản Linux CPU (~2 giây/câu), lưu `clip.ai.sensevoice.vi.srt`; mở lại dùng bộ nhớ đệm; bắt đầu giữa phim rồi tự lấp phần đầu; dịch phụ đề có sẵn (.srt) sang tiếng Anh. Chưa thử: Parakeet, Zipformer, Gemini (không có khoá), PikPak AI, máy chủ AI ngoài, và **mọi thứ trên Windows**.

**PlayerM** (Kotlin):
- `data/SubAi.kt` — mở SubAI bằng `runtime\bin\javaw.exe -cp "app\*" app.playerm.subai.Server --data %LOCALAPPDATA%\PlayerM --home app\resources\subai --watch-stdin`, thêm thư mục sherpa vào PATH; chết thì lần gọi sau mở lại. Danh sách máy chủ AI lưu `settings.json` khoá `aiConns` (khoá API riêng từng máy chủ mã hoá DPAPI, khoá `aiConnKey.<id>`), gửi sang SubAI lúc mở.
- `AiSubs.kt` — bật/tắt, mở phiên cho phim đang phát, hỏi câu mỗi ~0,7 giây, nhận ra tua (lệch > 3 giây), "Dừng chờ phụ đề khi tua", điền `subLine1/subLine2` theo cách hiện. Cách vẽ native: hiện bằng marquee của VLC. Dịch phụ đề có sẵn: tạm tắt phụ đề VLC. Lựa chọn lưu `settings.json`: `aiMode aiAsr aiTarget aiTranslator aiShow aiWait aiGpu`.
- Giao diện: menu PlayerM > **Phụ đề AI** (bật/tắt, kiểu, mô hình nghe, "Nghe lại bằng Parakeet", dịch sang, bộ dịch, cách hiện, dừng chờ khi tua), nút AI trên thanh điều khiển (menu nở rút gọn), hộp thoại **Mô hình và máy chủ AI** (tải/dừng/xoá, tiến trình, mở thư mục, thêm gói, máy chủ AI thêm/sửa/xoá/thử kết nối), **Dịch phụ đề có sẵn** (chọn phụ đề trong phim / file cạnh phim / file khác), Khoá Gemini có nút **Kiểm tra**.

**Đóng gói (CI, chưa chạy lần nào):** git clone thưa `k2-fsa/sherpa-onnx` tag v2.0.3 chỉ `sherpa-onnx/java-api` vào `build/sherpa-java` (Gradle thêm làm thư mục mã Java); tải `sherpa-onnx-v2.0.3-win-x64-jni.tar.bz2` (DLL), `llama-b12939-bin-win-cpu-x64.zip`, `llama-b12939-bin-win-vulkan-x64.zip`, ffmpeg BtbN `win64-lgpl` vào `build/subai-staging/{sherpa,llama-cpu,llama-vulkan,ffmpeg}` → task `bundleSubAi` chép vào `app/resources/subai`. Chép `java.exe`, `javaw.exe` (và `jli.dll` nếu thiếu) từ JDK dựng vào `runtime/bin`, rồi chạy `Server --check`. Zip sẽ lớn thêm khoảng 150–200 MB.

**Chỗ dễ vỡ khi dựng lần đầu:** (1) mã Kotlin mới chưa biên dịch được trong sandbox (Maven bị chặn) — có thể lỗi nhỏ; (2) `tar -xjf` trên runner Windows; (3) `runtime/bin/java.exe` chạy được không; (4) DLL sherpa nạp trên Windows.

**Việc kế tiếp:** chờ Sơn nói "build" → sửa lỗi dựng → Sơn thử. Hỏi Sơn loại card đồ hoạ. Vẫn chưa có kết quả thử build-15.

**Dựng 19/12/2026 22:54 (Sơn nói "Build"):** run 50507635877 lỗi biên dịch (trong hàm có biến `app`, viết đủ tên `app.playerm.data.SubAi` bị biến che → phải `import`). Sửa xong, run 50507912287 **thành công** → **`build-17`** (zip ~314 MB): https://github.com/PrimoGin/PlayerM/releases/tag/build-17. Bước `Server --check` trên runner Windows chạy được: java.exe đi kèm chạy, DLL sherpa-onnx nạp được, thấy ffmpeg và cả hai llama-server. **Sơn chưa thử trên máy.** Lần sau hỏi kết quả build-17 (và build-15).

## 14. Sau build-17 (19/12/2026 23:07–23:30) — ĐÃ DỰNG build-18, CHƯA THỬ

- Sơn báo card: **NVIDIA GeForce RTX 2060 (6 GB)**. Sơn chốt: **3 chế độ card** (Tự động / Chỉ dùng card / Chỉ CPU, cài `aiGpuMode`), **Hy-MT3: Vulkan đi kèm + gói CUDA tải thêm** (gói `llama-cuda` trong catalog: 2 file zip llama.cpp b12939 CUDA 12.4 + cudart, ~770 MB, `unzip: true`), **nghe vẫn CPU** (sherpa-onnx không có JNI GPU cho Windows; muốn nghe bằng card thì dùng máy chủ whisper qua mục Máy chủ AI).
- HyMt: thứ tự CUDA → Vulkan → CPU theo chế độ; chọn card nhiều VRAM nhất từ `llama-server --list-devices` (máy Sơn có 2 màn hình, có thể có card tích hợp) và truyền `--device`; CPU dùng `--device none`; kiểm "offloaded N/N layers to GPU" trong `llama-server.log`, không lên card thì thử cách sau. SubAI `/gpu` trả tên card.
- Sơn thử build-17 (đọc `subai.log` trên máy Sơn qua quyền đọc thư mục `%LOCALAPPDATA%\PlayerM`): **nghe chạy tốt** (phim NAS 2 giờ 39 phút tiếng Nhật, nghe xong cả phim trong ~4 phút, 1177 câu, tự khoá tiếng Nhật), nhưng **không dịch** vì chưa có khoá Gemini; báo chỉ hiện một lần trên Dynamic Island nên Sơn không thấy. Nút AI là danh sách dài kéo hết bề ngang, không có chỗ chọn Hy-MT3.
- Đã sửa: (1) **bảng Phụ đề AI mới** (`ui/AiPanel.kt`, rộng 420 dp): công tắc bật/tắt, dòng trạng thái, các nút chọn (chip) cho Làm gì / Mô hình nghe / Dịch sang / Bộ dịch (Gemini, Hy-MT3, máy chủ AI) / Card đồ hoạ / Cách hiện, chấm hồng + nút Tải hoặc Nhập khoá khi thiếu; cách vẽ native mở cùng bảng trong hộp thoại. (2) Bộ dịch không dùng được (chưa có khoá, hết lượt, máy chủ AI lỗi) mà Hy-MT3 đã tải → **tự dịch bằng Hy-MT3** và báo. (3) Chip trên video ghi tiếng nghe ra, bộ dịch đang chạy, hoặc "chưa dịch được (lý do)". (4) File .srt chưa dịch ghi đúng `.goc.srt` (trước ghi nhầm `.vi.srt`); bộ nhớ đệm lưu `srt_kind`, lưu thêm bản dịch khi dịch xong. File `...北野未奈.ai.sensevoice.vi.srt` trong `%LOCALAPPDATA%\PlayerM\subs` thật ra là tiếng Nhật.
- Đã thử trên Linux: gói zip giải nén, 3 chế độ card (Chỉ dùng card báo lỗi đúng khi không có card), tự chuyển Gemini → Hy-MT3 và lưu `.vi.srt`.

- Dựng 23:30 (Sơn nói "Build"): run 50511368122 thành công → **build-18**. Sơn chưa thử.

## 15. Bài học mang từ readerPM sang (20/12/2026, viết từ phiên readerPM) — đọc khi làm phát link web / HLS / torrent

Sơn dặn: "viết ra cách để sau dùng luôn cho PlayerM". Mã gốc ở repo PrimoGin/readerPM, nhánh `claude/project-thread-4u05yu`: `HlsGrab.java` (đọc playlist, tải đoạn, giải mã, `tsStart`), `AudioAhead.java` (đưa đoạn vào ffmpeg qua stdin), `TorrentStream.java` (torrent: ưu tiên mảnh, tìm `moov`), `LocalServer.java` (máy chủ 127.0.0.1 có Range).

### 15a. HLS có "đầu giả" (đoạn .ts ngụy trang thành ảnh) — VLC/ffmpeg báo lỗi, ExoPlayer xem được
- **Hiện tượng:** VLC "không phát được link này"; ffmpeg: `Error opening input files: Invalid data found when processing input`. Gặp ở một số trang web phát phim HLS (vd. máy chủ test.manyse.com).
- **Bản chất:** mỗi đoạn `.ts` bị gắn vài trăm byte đầu của một ảnh PNG/JPEG/GIF (đuôi file và Content-Type cũng giả ảnh) trước dữ liệu MPEG-TS thật. TS thật bắt đầu bằng byte đồng bộ `0x47`, lặp mỗi 188 byte. ExoPlayer tự dò 0x47 nên chạy; VLC và ffmpeg thấy "ảnh" nên bỏ.
- **Tìm chỗ bắt đầu thật** (readerPM `HlsGrab.tsStart`): nếu `d[0]==0x47 && d[188]==0x47` → 0; không thì quét tối đa 64 KB đầu, lấy offset `o` đầu tiên có `d[o]==0x47 && d[o+188]==0x47 && d[o+376]==0x47`; không thấy → 0 (không phải TS, để nguyên). Thử thật: cắt 308 byte mỗi đoạn, ffmpeg đọc được.
- **Thứ tự xử lý một đoạn:** tải (giữ Referer, User-Agent, Cookie của trang; hỗ trợ `#EXT-X-BYTERANGE`) → nếu playlist có `#EXT-X-KEY:METHOD=AES-128` thì giải mã trước (AES/CBC/PKCS5, khoá 16 byte tải từ URI, IV lấy từ `IV=0x…` hoặc số thứ tự đoạn `MEDIA-SEQUENCE + i` viết big-endian vào 8 byte cuối) → rồi mới `tsStart` cắt đầu giả → đưa ra.
- fMP4 (`#EXT-X-MAP:URI=…` = đoạn init): gửi init trước, các đoạn sau không cần `tsStart`.
- **Cách cho VLC (libVLC/vlcj) phát được — chưa làm, đã chốt hướng:** proxy HLS trên 127.0.0.1:
  1. Trình phát mở `http://127.0.0.1:PORT/hls/<id>/index.m3u8` thay link gốc.
  2. Proxy tải playlist gốc, viết lại: playlist con (biến thể) và mọi đoạn → đường dẫn của proxy (`/hls/<id>/seg?n=…`); **bỏ dòng `#EXT-X-KEY`** vì proxy đã giải mã; giữ `#EXTINF`, `#EXT-X-TARGETDURATION`, `#EXT-X-MEDIA-SEQUENCE`, `#EXT-X-ENDLIST`, `#EXT-X-DISCONTINUITY`. Playlist live thì tải lại theo nhịp.
  3. Mỗi yêu cầu đoạn: tải → giải mã → `tsStart` → trả `Content-Type: video/mp2t`.
  4. Làm **chung cho mọi luồng HLS**, không viết riêng cho trang nào. Có thể chỉ bật khi VLC báo lỗi lần đầu, hoặc luôn bật cho HLS (chi phí nhỏ).
  5. Tải trước 2–3 đoạn song song để mượt.
- Sơn chốt 20/12 14:32: player tự dùng, mục đích xem được và chạy phụ đề AI → làm được. Ranh giới vẫn giữ: không gắn bộ tìm phim/torrent (Torrentio, kho Stremio, "tự thêm nguồn rồi hiện bảng kết quả"), không lách giới hạn trả phí (vd. TorBox API gói free), không phá DRM.

### 15b. Đọc trước tiếng cho phụ đề AI với HLS
- `ffmpeg -ss X -i playlist.m3u8` **không nhảy** tới X với HLS (thử ffmpeg 6.1: luôn đọc từ đầu); demuxer hls của ffmpeg còn từ chối đoạn có đầu giả.
- Cách readerPM: tự đọc playlist, chọn biến thể băng thông thấp nhất (hoặc playlist chỉ tiếng nếu có `#EXT-X-MEDIA:TYPE=AUDIO`), tìm đoạn chứa thời điểm cần (cộng dồn `#EXTINF`), rồi chạy `ffmpeg -i pipe:0 -vn -sn -dn -map 0:a:0? -ac 1 -ar 16000 -c:a pcm_s16le -f wav pipe:1`, một luồng khác ghi lần lượt các đoạn (đã giải mã + cắt đầu giả; fMP4 thì init trước) vào stdin. Thời gian câu = giờ bắt đầu đoạn đầu tiên + số mẫu đã đọc / 16000. Bỏ 44 byte đầu WAV.
- Nhận ra HLS khi URL không có `.m3u8`: đọc vài KB đầu, có `#EXTM3U` hoặc Content-Type chứa `mpegurl`.

### 15c. Phát file đang tải dở (torrent, hay file trên NAS đang ghi)
- Nhiều MP4 để chỉ mục `moov` ở **cuối** file (với phim 4K dài: vài MB). Trình phát đứng ở 0:00 tới khi đọc được nó.
- Tìm `moov`: đọc tiêu đề hộp cấp 1 từ đầu file (4 byte cỡ big-endian + 4 byte loại; cỡ 1 → 8 byte cỡ 64-bit tiếp theo; cỡ 0 → tới hết file), nhảy qua từng hộp (`ftyp`, `mdat`…) tới khi gặp `moov` → chỉ ưu tiên tải đúng đoạn đó + vài MB đầu. MKV: chỉ mục (Cues) ở cuối nhưng không bắt buộc để bắt đầu phát.
- Máy chủ nội bộ phải trả đúng Range (206, Content-Range); đọc phần chưa có thì chờ (đừng trả rỗng), timeout phía trình phát ≥30 s. Khi phải chờ quá ~0,7 s, hiện viên nhỏ góc trên phải ("62%" / "2,3 MB/s"), bấm thì nở ra câu đủ "Đang tải đầu phim x/y MB · tốc độ · n nguồn", 4 s tự thu (Sơn chê bản to giữa màn hình "che nhiều").
- Thư mục tạm của torrent đặt theo info hash để mở lại thì tải tiếp, không tải lại từ đầu.

## 16. Thử build-18 (20/12/2026 22:42) — lỗi chọn card, đã sửa, CHƯA DỰNG

- Máy Sơn có **2 card**: `Vulkan0: Intel(R) Iris(R) Xe Graphics (32601 MiB)` (tích hợp, báo cả RAM máy) và `Vulkan1: NVIDIA GeForce RTX 2060 (6169 MiB)`. Bản 18 chọn theo bộ nhớ → chọn nhầm Intel. Thêm nữa llama-server b12939 không in "offloaded N/N layers" ở log mặc định → bị coi là không lên card → chế độ "Chỉ dùng card" báo lỗi.
- Sửa: `HyMt.rank()` xếp hạng card (NVIDIA/GeForce/RTX, Radeon RX/Pro, Intel Arc A = 3; Intel Iris/UHD, AMD Radeon Graphics tích hợp = 1; llvmpipe/Basic Render = 0), cùng hạng mới so bộ nhớ. Kiểm lên card chỉ báo hỏng khi log ghi rõ "offloaded 0/N".
- 22:46 Sơn để "Tự động" → Hy-MT3 chạy CPU nhưng chỉ ~2,4 chữ/giây (log llama-server), vì SubAI đang nghe cả phim cùng lúc (sherpa + ffmpeg + VLC chiếm CPU): mẻ 8 câu đầu mất >90 giây, phụ đề chỉ có tiếng gốc. Sửa: khi Hy-MT3 chạy CPU thì nghe chỉ đi trước 3 phút (`Session.leadNow()`). Cách chữa chính là chạy trên RTX 2060 (sửa chọn card ở trên).

## 17. 20/12/2026 22:51–23:40 — chọn card, mô hình từ readerPM, Groq, sửa lỗi giao diện — CHƯA DỰNG

Sơn yêu cầu + chốt (22:51–22:53): danh sách card theo hãng để chọn (Tự động / từng card / Chỉ CPU; NVIDIA chạy CUDA nếu đã tải gói, không thì Vulkan); đưa **cả 4 mô hình mới của readerPM** (Haas-ja, Qwen3-ASR 0.6B, DPDFNet, Moonshine Nhật/Hàn/Trung/Việt) và **Groq**.
- **sherpa-onnx nâng lên 2.0.4** (Haas-ja cần). CI clone java-api v2.0.4 + tải `sherpa-onnx-v2.0.4-win-x64-jni.tar.bz2`. Đã chạy thử trên Linux với JNI 2.0.4: SenseVoice + DPDFNet, Qwen3-ASR (nghe đúng 13/13 câu clip, tokenizer là thư mục con).
- Catalog thêm `haas-ja` (nemo_transducer, louder), `qwen3-asr` (engine qwen3asr), `moon-ja/ko/zh/vi` (engine moonshine, chỉ dùng khi xem trực tiếp — phim không phải trên máy/NAS), `denoise` (kind filter). URL/cỡ/sha lấy từ readerPM ModelPack (release `asr-models` của readerPM-Public-APK). Models cho phép file trong thư mục con, xoá/cỡ đệ quy.
- Session: Tự chọn = SenseVoice bỏ phiếu tiếng → chuyển Parakeet (Anh/châu Âu), Haas-ja (Nhật), Moonshine (Nhật/Hàn/Trung/Việt khi xem trực tiếp). Parakeet/Haas nghe lại phần trước hình. DPDFNet lọc từng câu khi bật (`denoise`, mặc định bật nếu đã tải). Tên srt: haasja, qwen3asr, moonshine.
- `Groq.java` (chuyển từ readerPM): openai/gpt-oss-120b mặc định, giãn 2,5 giây, hết lượt ghi `groq.json`. Chuỗi thay thế: Gemini ↔ Groq (khi có khoá) → Hy-MT3. PlayerM gửi `geminiKey`, `groqKey`, `groqModel` theo phiên. Hộp "Khoá Groq…" có Kiểm tra (liệt kê mô hình, bấm để chọn).
- Card: SubAI `/gpu` liệt kê mọi card (hãng, bộ nhớ, rời/tích hợp) theo llama-server Vulkan (+CUDA nếu đã tải). Cài `aiGpuCard` = auto / cpu / tên card; HyMt nhận `gpuCard`. Bỏ chế độ "Chỉ dùng card" (chọn hẳn card thay vào đó; lỗi thì lùi CPU và báo).
- Sửa giao diện: menu con nhiều tầng (trước chỉ 2 tầng → "Dịch sang/Bộ dịch/Card…" không mở); ô Tìm nhanh hàng cao 48 dp + lineHeight (chữ nhóm bị đè); cuộn chuột trên hình đổi âm lượng ±5% (cả cách vẽ native).

## 18. Mở link web (20/12/2026 23:06–) — CHƯA DỰNG

Sơn: "VLC có phát link web, PlayerM cũng phải có". Sơn chốt: hộp **Mở link… (Ctrl+L)** + **Ctrl+V trong cửa sổ** (khi không gõ chữ) + **tab "Link"** nhớ 20 link gần đây; **proxy HLS cho mọi luồng HLS** (mục 15a); **YouTube và trang khác qua yt-dlp** (đóng kèm yt-dlp.exe + deno.exe vì yt-dlp từ 2025.11 cần JavaScript runtime cho YouTube).
- Java core: `Hls.java` (đọc playlist master/biến thể/#EXT-X-MEDIA, đoạn, BYTERANGE, AES-128 + IV theo số thứ tự, `tsStart` cắt đầu giả, fMP4 init, `forAudio` chọn playlist tiếng hoặc biến thể nhẹ nhất), `HlsProxy.java` (StreamServer `/hls/<id>/index.m3u8`, viết lại playlist con `p/vN|rN.m3u8`, đoạn `s/<pl>/<seq>.ts`, init `i/<pl>.mp4`, bỏ #EXT-X-KEY và BYTERANGE, tải trước 3 đoạn, playlist trực tiếp thì tải lại), `Web.java` (link trực tiếp: đuôi media hoặc đọc thử Content-Type/#EXTM3U; trang web: `yt-dlp -J --no-playlist -f "bv*[height<=1080]+ba/b[height<=1080]/b"` + `--js-runtimes deno:<path>`; lấy video, tiếng riêng, http_headers, title, duration).
- Kotlin: `WebSource` (tab Link, nhớ 1 giờ link đã lấy, HLS → proxy, link thường → `:http-user-agent`/`:http-referrer`, tiếng riêng → `:input-slave=`), `Actions.openLink/pasteLink`, `Dlg.OpenLink` (tự điền link từ bộ nhớ tạm, ô Referer tuỳ chọn).
- SubAI: `Audio.HEADERS` (gửi `-headers` cho ffmpeg) và `Audio.HLS` → đọc tiếng HLS theo mục 15b (tự đọc playlist, tìm đoạn chứa thời điểm, ghi đoạn đã giải mã + cắt đầu giả vào stdin ffmpeg). Session nhận `headers`, `hls`. PlayerM gửi link tiếng gốc (không qua proxy) cho phụ đề AI.
- Thử trên Linux: luồng HLS có đầu giả (PNG 308 byte) → ffmpeg đọc thẳng báo "Output file does not contain any stream"; qua proxy đọc đủ 50,6 giây; luồng AES-128 qua proxy cũng đọc đủ. SubAI nghe HLS có đầu giả từ giữa phim (vị trí 30 s → bắt đầu đoạn 25 s), giờ câu đúng. yt-dlp (bản Python) lấy được HLS nhúng trong trang thử, có Referer. Chưa thử YouTube thật (sandbox không vào được).
- CI tải `yt-dlp.exe` (latest) và `deno-x86_64-pc-windows-msvc.zip` (latest) vào `app/resources/subai/ytdlp`.

**Nguồn mô hình (Sơn chốt 20/12 23:18: giữ như hiện giờ, Sơn tự tải trong app, không đóng vào zip):** mọi mô hình tải từ repo công khai `PrimoGin/readerPM-Public-APK`, release `asr-models` (Silero, SenseVoice, Parakeet, Zipformer, Haas-ja, Qwen3-ASR, Moonshine, DPDFNet) và `mt-models` (Hy-MT3); gói CUDA từ release `b12939` của `ggml-org/llama.cpp`. Kiểm 20/12 23:20: cả 37 link trả 200. **Phiên readerPM không được xoá hay đổi tên file trong hai release này** (PlayerM kiểm sha256 theo tên file); muốn thay mô hình thì thêm file tên mới rồi sửa cả `ModelPack.java` (readerPM) lẫn `catalog.json` (PlayerM).

**Kế hoạch tách nguồn mô hình (Sơn 20/12 23:20):** hiện giờ dùng chung release của readerPM; **khi PlayerM hoàn thành thì chuyển mô hình về GitHub riêng của PlayerM** ("nước sông không phạm nước giếng"). Cách làm khi tới lúc: tạo repo **công khai** riêng (vd. `PrimoGin/PlayerM-Models`; repo PlayerM là private nên app không tải được file release của nó nếu không có token), workflow chép nguyên các file của release `asr-models`, `mt-models` sang (giữ tên file, sha256 không đổi), rồi chỉ đổi phần URL trong `catalog.json`. Mô hình đã tải trên máy Sơn vẫn dùng được, không phải tải lại.

**Dựng bản 20 (20/12/2026 23:24, Sơn nói "build"):** run 50649936023 lỗi biên dịch (lại lỗi tên `app.playerm.core.Web` bị biến `app` che → luôn dùng `import`, đừng viết đủ tên `app.playerm.…` trong hàm có biến `app`). Sửa, run 50650338924 **thành công** → **build-20** (số theo lần chạy CI; lần lỗi chiếm số 19). Gồm mục 16–18. Sơn chưa thử.

## 19. 21/12/2026 sáng — ảnh nhỏ thư viện; bỏ phát file đang tải — CHƯA DỰNG

- Sơn: **không làm phát phim đang tải dở trên NAS (mục 15c)** — "máy tính dễ thao tác hơn điện thoại, không cần all in one, PlayerM chỉ cần chơi được đa phương tiện".
- **Ảnh nhỏ + thời lượng** (`data/Thumbs.kt`): phim trên máy và NAS → ffmpeg đi kèm đọc thời lượng (dòng `Duration:`) rồi lấy 1 khung ở 10% phim (tối đa giây 300), rộng 320; PikPak dùng `thumbnail_link` + thời lượng PikPak cho sẵn (không có ảnh thì thôi, không đọc phim qua mạng); link web không làm. Lưu `%LOCALAPPDATA%\PlayerM\thumbs\<sha1>.jpg/.txt`, nhớ 300 cái trong bộ nhớ, tối đa 2 việc cùng lúc. Cài đặt có ô tắt và nút xoá ảnh đã lưu.
- Hàng thư viện: ô 72×40 dp 16:9, thời lượng góc phải dưới, vạch hồng "xem dở" ở đáy; **thư mục vẽ hình thư mục** (tai + thân, màu tím nhấn phụ) thay dấu ▸; dòng phụ "Thư mục" nếu không có ghi chú.
- Sơn tưởng mục chọn card đã áp cho cả nghe; thực tế chỉ áp cho Hy-MT3 (dịch). Đang bàn cách nghe bằng card (xem trả lời 21/12).
- **Phím tắt gom về một bảng** (`Shortcuts.kt`, mã phím AWT): cửa sổ Compose (`Key.nativeKeyCode`) và ô video native (KeyListener AWT) dùng chung; trang "Phím tắt" tự sinh theo nhóm. Sửa khi rà: cách vẽ native trước chỉ nhận phím không có Ctrl (Ctrl+O/L/K/V không chạy khi ô video giữ bàn phím); ↑/↓ đổi 10% còn cuộn chuột 5% → thống nhất 5%; thêm Ctrl+, mở Cài đặt. **Sơn sẽ gửi bảng phím của PotPlayer** để đổi theo — chỉ cần sửa `Shortcuts.all` (và chữ phím trong menu).
- **Phím theo PotPlayer** (Sơn gửi danh sách gist intuited/5dc06c59…, chốt 21/12 06:15): A = bản tiếng kế (AI sang **Alt+I**); F = khung hình kế (toàn màn hình: Enter / Alt+Enter / nhấp đúp); Ctrl+K giữ Tìm nhanh; Ctrl+, theo PotPlayer (phụ đề sớm 5 s), **Cài đặt sang F5**; PgUp/PgDn giữ tập trước/kế. Thêm: ←/→ 5 s, Ctrl 30 s, Shift 1 phút, Ctrl+Alt 5 phút; Backspace đầu / Ctrl giữa / Shift 30 s trước hết; G tới thời điểm (hộp nhập h:mm:ss, giây, %); C/X/Z tốc độ (bậc 0.25…4x); Shift+PgUp/PgDn chương; , . / lệch phụ đề 0,5 s (Ctrl 5 s, Alt 50 s; áp cả phụ đề AI qua `app.subDelayMs`); Shift+, . / lệch tiếng 0,1 s; Alt+H hiện/ẩn phụ đề, Alt+L phụ đề kế, Alt+O hoặc L nạp phụ đề; Ctrl+T luôn nằm trên; Ctrl+F5/F6 đổi tỉ lệ; Ctrl+E lưu ảnh (Ảnh\PlayerM), Ctrl+C chép khung hình; F2 mở thư mục, F3 mở video, Ctrl+U mở link, Ctrl+Y mở lại phim vừa xem, F4 đóng video, F6 danh sách. Chưa làm (VLC/PlayerM không có hoặc chưa cần): khung hình trước (D), cỡ cửa sổ 0–9, chỉnh cỡ/vị trí phụ đề, lật/xoay hình, âm lượng hệ thống.
- **Biểu tượng app** (21/12 06:37): Sơn gửi ảnh cuộn phim 512×512 (kiểu Flaticon) → `src/main/resources/icon.png` (cửa sổ, thanh tác vụ, logo góc menu PlayerM thay chấm hồng) và `packaging/icon.ico` (16–256 px, `windows.iconFile` cho PlayerM.exe). Ghi nguồn Flaticon trong Giới thiệu. **Vẫn đóng bản portable zip như cũ**; bộ cài .exe để sau khi Sơn bảo.

## 20. 21/12/2026 06:43 — nghe tiếng bằng card đồ hoạ (DirectML) — CHƯA DỰNG, CHƯA THỬ

Sơn: "Thêm luôn nghe tiếng bằng card vào nhé, rồi ghi vào handoff, anh chuyển qua claude duet làm tiếp".

### 20a. Cách làm
- Nghe tiếng (sherpa-onnx) trước giờ **chỉ chạy CPU**; mục chọn card chỉ áp cho Hy-MT3. Bản sherpa-onnx JNI chính thức cho Windows không có card. Chọn **DirectML** (chạy mọi hãng: NVIDIA, AMD, Intel; có sẵn trong Windows 10/11, không phải tải CUDA ~1 GB).
- **Workflow mới `.github/workflows/build-sherpa-dml.yml`** (chạy tay, một lần; chạy lại khi đổi bản sherpa): dựng sherpa-onnx **v2.0.4** JNI với `-DSHERPA_ONNX_ENABLE_DIRECTML=ON -DBUILD_SHARED_LIBS=ON -DSHERPA_ONNX_ENABLE_JNI=ON` (cờ giống workflow `windows-x64-jni.yaml` của sherpa), đăng vào release **`sherpa-dml-v2.0.4`** của repo PlayerM (file `sherpa-dml.zip`; bước xoá bản cũ chỉ xoá `build-N` nên release này được giữ). Hai chỗ vá mã sherpa trước khi dựng (script Python trong workflow):
  1. `cmake/onnxruntime-win-x64-directml.cmake`: sherpa mặc định tải onnxruntime DirectML **1.14.1** (quá cũ cho Qwen3-ASR/Moonshine) → thay URL bằng gói NuGet `Microsoft.ML.OnnxRuntime.DirectML` **1.28.2** (trùng bản onnxruntime CPU của sherpa 2.0.4; NuGet không có thì bản mới nhất), bỏ URL_HASH. DirectML.dll lấy đúng bản ghi trong `.nuspec` của gói onnxruntime (đè lên DirectML 1.15.0 sherpa tự tải).
  2. `sherpa-onnx/csrc/session.cc`: sherpa gắn DirectML vào **card số 0** (máy Sơn có thể là Intel Iris Xe). Vá thành hàm `PlayerMDmlDevice()` dò card bằng DXGI: biến môi trường **`PLAYERM_DML_ADAPTER`** = một phần tên card (như tên llama-server báo, "NVIDIA GeForce RTX 2060") thì lấy card đó; "auto"/không thấy tên → card nhiều bộ nhớ riêng nhất (card rời).
  - Đã chạy thử script vá trên mã sherpa 2.0.4 trong sandbox (khớp cả hai chỗ). **Chưa dựng trên Windows lần nào**: có thể vỡ ở bước cmake/biên dịch (ví dụ đường nupkg, `dxgi1_6.h`, đường DLL lúc gói) → đọc log CI rồi sửa workflow.
- `build-windows.yml`: bước mới "Lấy sherpa-onnx DirectML" tải `sherpa-dml.zip` từ release trên vào `build/subai-staging/sherpa-dml` → trong bản zip là `app/resources/subai/sherpa-dml` (cạnh `sherpa` bản CPU). **Chưa có release đó thì bước bỏ qua, bản dựng vẫn chạy, nghe bằng CPU.**
- **Một tiến trình chỉ nạp được một onnxruntime** → chọn lúc mở SubAI:
  - `SubAi.kt`: card chọn (`aiGpuCard`) khác "cpu" và có `sherpa-dml\sherpa-onnx-jni.dll` → mở SubAI với `--asr-gpu`, PATH trỏ `sherpa-dml`, đặt `PLAYERM_DML_ADAPTER` = tên card (hoặc "auto"). `ensure()` thấy card nghe đổi → `stop()` êm (SubAI tự tắt llama-server) rồi mở lại. Đổi card trong panel đã gọi `ai.changed()` → mở lại phiên → SubAI mở lại.
  - SubAI `Tools`: `asrGpu`, `hasSherpaDml()`, `sherpaDir()` (sherpa-dml hay sherpa), `asrProvider()` ("directml"/"cpu"). `Server`: cờ `--asr-gpu`; `/health` và `/gpu` trả `asr`, `sherpaDml`, `asrRunning`.
  - `Asr.Sherpa`: mở với provider "directml" (1 luồng), **mở lỗi → tự về CPU**; **nghe lỗi trên card → đóng, mở lại bằng CPU, nghe lại câu đó** (log `subai.log`: "... nghe bằng card (DirectML)" / "... chuyển sang CPU"). `Asr.running` = "card"/"cpu" cho PlayerM hiện. Lỗi văng hẳn tiến trình (crash trong DLL) thì không bắt được: SubAI chết, PlayerM mở lại ở lần gọi sau → nếu lặp lại, chọn "Chỉ CPU".
  - Silero VAD và DPDFNet **vẫn chạy CPU** (nhỏ, chạy từng đoạn ngắn; đưa lên card lợi ít, rủi ro nhiều).
- Giao diện: panel AI, mục "Mô hình nghe" có thêm **"Card đồ hoạ nghe tiếng"** (hay "Card đồ hoạ (nghe + Hy-MT3)" khi bộ dịch là Hy-MT3 — **dùng chung một lựa chọn card**), dòng báo đang nghe bằng card hay CPU (hỏi `/health` mỗi vòng). Bản không có sherpa-dml thì báo "đang nghe bằng CPU". Hộp chọn card (menu AI → card) ghi rõ cả nghe lẫn Hy-MT3.
- Kiểm tra trong sandbox: SubAI biên dịch (javac với java-api 2.0.4) và `--check --asr-gpu` khi không có sherpa-dml → về `sherpa` CPU đúng. **Kotlin chưa biên dịch** (chỉ CI). **Chưa thử DirectML thật** (sandbox Linux, không card).

### 20b. Còn ngỏ / cần thử trên máy Sơn
- Mô hình nào chạy được trên DirectML: SenseVoice, Zipformer/Parakeet (transducer) thường được; Qwen3-ASR, Moonshine (decoder có cache động) có thể lỗi hoặc chậm hơn CPU → đã có tự về CPU, nhưng cần đo. So tốc độ: xem thời gian nghe 1 câu trong `subai.log` khi chọn RTX 2060 và khi chọn "Chỉ CPU".
- Hy-MT3 (llama-server, Vulkan/CUDA) và nghe (DirectML) cùng trên RTX 2060 6 GB: VRAM có đủ không (Hy-MT3 ~2–3 GB + mô hình nghe vài trăm MB → chắc đủ).
- Tên card: llama-server (Vulkan) và DXGI có thể ghi tên khác nhau; vá dùng so khớp chuỗi con, không khớp thì lấy card nhiều VRAM nhất.
- Sau này (chưa làm, chỉ ghi): gói "nghe bằng CUDA" cho NVIDIA (sherpa-onnx bản cuda + onnxruntime-gpu + cuDNN, ~1–1,5 GB, tải trong app như gói llama-cuda) nếu DirectML chậm.

### 20c. Tệp đổi
`.github/workflows/build-sherpa-dml.yml` (mới), `.github/workflows/build-windows.yml`, `subai/Tools.java`, `subai/Server.java`, `subai/Asr.java`, `data/SubAi.kt`, `AiSubs.kt`, `ui/AiPanel.kt` (thêm `GpuChips` dùng chung), `ui/AiDialogs.kt`.

### 20d. Bản dựng kế (sau build-20) sẽ có
1. Biểu tượng app mới (cuộn phim): PlayerM.exe, cửa sổ, thanh tác vụ, logo menu. Vẫn portable zip.
2. Phím tắt theo PotPlayer (mục 19), một bảng dùng chung cho cửa sổ và ô video, trang Phím tắt tự sinh; Cài đặt sang F5, AI sang Alt+I.
3. Thư viện: ảnh nhỏ + thời lượng (máy, NAS, PikPak), vạch xem dở, hình thư mục mới; Cài đặt có ô tắt ảnh nhỏ và nút xoá ảnh đã lưu.
4. Nghe tiếng bằng card (DirectML) — chỉ có nếu đã chạy workflow sherpa-dml trước (đã chạy 21/12, mục 20f).
5. Đo tốc độ nghe (card / CPU) + chú thích Qwen3-ASR, Moonshine có thể chậm hơn trên card (mục 21).

### 20e. Việc kế tiếp (cho phiên Claude Duet, 21/12 — cũ, cách dựng hiện hành ở mục 0b)
0. **Quy tắc Sơn chốt 21/12/2026 10:52:** khi "build", **chỉ chạy lại workflow sherpa-dml khi có thay đổi** (sửa `build-sherpa-dml.yml` hoặc đổi bản sherpa-onnx); không thì dùng luôn release `sherpa-dml-v2.0.4` có sẵn (kiểm release còn `sherpa-dml.zip`) rồi chạy thẳng "Build Windows (PlayerM)". Tương tự release `ffmpeg-win`: chỉ dựng lại khi sửa `tools/ffmpeg` hoặc `build-ffmpeg.yml`.
1. (Lần đầu, đã làm 21/12) Khi Sơn nói **"build"**: chạy **"Dựng sherpa-onnx DirectML (nghe tiếng bằng card)"** trước (Actions → workflow đó → Run workflow), đợi xong (dựng C++ ~20–40 phút), xem release `sherpa-dml-v2.0.4` có `sherpa-dml.zip` (trong có `sherpa-onnx-jni.dll`, `onnxruntime.dll`, `DirectML.dll`, `VERSION.txt`). Lỗi thì sửa workflow, chạy lại (chỉ tốn lần dựng này, không đụng bản PlayerM).
2. Rồi chạy "Build Windows (PlayerM)" như thường → `build-21`. Nếu sherpa-dml còn lỗi mà Sơn muốn có bản ngay: build PlayerM vẫn được (bỏ qua nghe bằng card).
3. Sơn thử: AI → Nghe tiếng phim, chọn card RTX 2060 → xem dòng "Đang nghe bằng card"; gửi `%LOCALAPPDATA%\PlayerM\subai.log` nếu lỗi.
4. Commit của phiên này: `[skip ci]` (workflow chỉ chạy tay nên push không tự dựng).

### 20f. Đã dựng sherpa-onnx DirectML (21/12/2026, Claude Duet; Sơn: "Chạy sherpa-dml ngay")
- Lần 1 (run 50700090956): hỏng ở bước vá mã: Python trên runner Windows ghi tệp bằng cp1252, gặp chữ tiếng Việt trong chú thích C++. Sửa `f291836`: đọc/ghi UTF-8, chú thích C++ viết ASCII, gói onnxruntime chép thành `ort-dml.zip` cho CMake chắc chắn giải nén.
- Lần 2 (run 50700631566): biên dịch sherpa-onnx DirectML **thành công** (~20 phút), hỏng ở bước gói: Git Bash trên runner không có `unzip`. Sửa `5112a6a`: lấy `DirectML.dll` + `LICENSE.txt` bằng Python, bỏ `DirectML.Debug.dll`.
- Lần 3 (run 50702284636): **thành công**. Release `sherpa-dml-v2.0.4` (pre-release) có `sherpa-dml.zip` 17,7 MB: `sherpa-onnx-jni.dll` (5,99 MB, có vá chọn card `PLAYERM_DML_ADAPTER`, chỉ cần `onnxruntime.dll` + `dxgi.dll`), `onnxruntime.dll` (DirectML), `DirectML.dll`, `DirectML-LICENSE.txt`, `VERSION.txt`.
- **Khác dự tính:** NuGet chưa có `Microsoft.ML.OnnxRuntime.DirectML` 1.28.2 nên lấy bản mới nhất **1.24.4**; DirectML theo .nuspec là **1.15.4**. sherpa-onnx 2.0.4 biên dịch được với 1.24.4. Mô hình nào dùng phép mà onnxruntime 1.24 DirectML chưa có (có thể Qwen3-ASR, Moonshine) sẽ tự về CPU (mục 20a) — cần xem `subai.log` khi Sơn thử.
- `onnxruntime.dll` cần MSVCP140/VCRUNTIME140 (như bản CPU). Nếu máy báo thiếu DLL thì SubAI tự về CPU; ghi nhận ở đây để biết khi đọc log.
- Chưa dựng PlayerM: build-21 chờ Sơn nói "build" (chỉ chạy "Build Windows (PlayerM)", bước "Lấy sherpa-onnx DirectML" sẽ tải release trên).

## 21. 21/12/2026 — Đo tốc độ nghe (card / CPU), chú thích Qwen3-ASR và Moonshine — CHƯA DỰNG

Sơn hỏi vì sao Qwen3-ASR và Moonshine có thể không chạy được trên onnxruntime DirectML 1.24.4. Đã kiểm tra trong sandbox (onnxruntime 1.24.4 bản CPU): **cả hai nạp được**, nên bản 1.24.4 không phải lý do.
- Qwen3-ASR (3 tệp): opset 17, toàn phép ONNX chuẩn; encoder/decoder là int8 (MatMulInteger + DynamicQuantizeLinear, ~300 chỗ ở decoder), decoder có bộ đệm KV 28 lớp (`cache_key_N`/`cache_value_N`, cỡ max_total_len), mỗi chữ phải chép qua lại RAM ↔ card. Đoán: chạy được nhưng có thể chậm hơn CPU.
- Moonshine (.ort, định dạng ORT v6, opset 18): đã tối ưu sẵn cho CPU, có phép gộp com.microsoft (DynamicQuantizeMatMul, MatMulIntegerToFloat, FusedMatMul, FusedConv, Gelu); decoder gộp là một nút `If` (hai nhánh có/không bộ đệm). Đoán: DirectML không nhận hết, onnxruntime đẩy phần đó về CPU, dữ liệu đi lại nhiều → chậm. Nếu sau này cần: dùng bản .onnx chưa tối ưu của Moonshine để DirectML tự gộp.
- Lỗi thật trên card thì SubAI tự về CPU (mục 20a), nên rủi ro là chậm, không hỏng.

Sơn chốt (21/12 08:01): viết **"Đo tốc độ nghe"**, và thêm dòng chú thích dưới Qwen3-ASR và Moonshine: "Có thể chậm hơn nếu nghe bằng card (GPU)".
- SubAI `Bench.java` (mới): `POST /bench/start` (cùng nguồn phim với phiên: url, headers, hls, audioIndex/audioLang, position; `seconds` mặc định 30), `GET /bench`, `POST /bench/cancel`. Đọc đoạn tiếng bằng ffmpeg, cắt câu bằng Silero VAD (cùng thông số), rồi mỗi gói nghe đã tải (kiểu sensevoice, transducer, nemo_transducer, qwen3asr, moonshine; không đo máy chủ AI) nghe cùng các câu: bằng card (nếu tiến trình chạy sherpa-dml) rồi bằng CPU. Ghi: thời gian mở, lần nghe đầu (card dựng phép tính, tính riêng), thời gian nghe các câu còn lại (`measuredMs` = tiếng nói của các câu đó), có về CPU không, lỗi, 120 chữ đầu nghe được. Mỗi lần đo ghi một dòng vào `subai.log`.
- Một tiến trình chỉ có một onnxruntime: bản sherpa-dml vẫn có CPU EP, nên cùng một tiến trình đo được cả card lẫn CPU. Chọn "Chỉ CPU" hoặc bản không có sherpa-dml thì chỉ đo CPU.
- `Asr.Sherpa` thêm hàm dựng `(models, pack, language, force, report)`: `force` = "directml"/"cpu", `report=false` để đo không làm sai dòng "đang nghe bằng card/CPU" của phiên thật.
- PlayerM: menu Phụ đề AI → **"Đo tốc độ nghe (card / CPU)…"** (thay mục "Mô hình và máy chủ AI…" bị lặp hai lần trong menu), nút "Đo tốc độ nghe…" cuối bảng AI, hộp thoại `AsrBenchDialog` (AiDialogs.kt): mỗi mô hình một thẻ, dòng Card / CPU ("nghe X giây tiếng mất Y giây (nhanh gấp N lần) · mở · lần đầu"), "Nên dùng card/CPU cho mô hình này". `AiSubs.benchBody()` dùng chung `sessionBody(e, bench = true)` (không gửi khoá).
- Chú thích: `catalog.json` thêm `gpuNote` cho `qwen3-asr`, `moon-ja/ko/zh/vi`; `Models.describe()` trả `gpuNote`; hộp Mô hình (PackCard) hiện dòng hồng dưới mô tả; bảng AI: gợi ý Qwen3-ASR và Tự chọn (nhắc Moonshine) thêm dòng đó; hộp đo cũng hiện.
- Kiểm tra: SubAI biên dịch (javac + java-api sherpa 2.0.4); chạy thử `/bench` trên Linux (JNI 2.0.4 CPU) với Obama.wav, 30 s từ giây 60: 4 câu, Qwen3-ASR CPU mở 3,8 s, lần đầu 3,2 s, nghe 16,2 s tiếng mất 6,0 s; Moonshine-ja chạy (nghe tiếng Anh ra chữ Nhật, đúng là sai mô hình). **Kotlin chưa biên dịch** (chỉ CI). **Chưa đo card thật.**
- Tệp đổi: `subai/Bench.java` (mới), `subai/Asr.java`, `subai/Models.java`, `subai/Server.java`, `resources/subai/catalog.json`, `AiSubs.kt`, `Main.kt`, `ui/Dialogs.kt`, `ui/AiDialogs.kt`, `ui/AiPanel.kt`.

**Dựng build-21 (21/12/2026 08:24, Sơn nói "build"):** run 50707276020 (commit 07ba072) **thành công lần đầu**, không lỗi biên dịch Kotlin. Bước "Lấy sherpa-onnx DirectML" tải được release `sherpa-dml-v2.0.4` (zip có `sherpa-onnx-jni.dll`, `onnxruntime.dll`, `DirectML.dll`). `PlayerM-portable.zip` 400 MB (build-20: 382 MB). Bước dọn tự xoá build-17. Gồm mục 19, 20, 21. **Chưa thử trên máy Sơn.**

## 22. 21/12/2026 — Kế hoạch làm PlayerM nhẹ bớt — Sơn chọn 1–4 + ffmpeg (10:07), đã viết mã ở mục 23

Sơn: "tham vấn cho anh cách tinh chỉnh cho app nhẹ bớt", rồi "Note vào handoff nhé". Chưa sửa mã.

**Đo build-21** (`PlayerM-portable.zip` 400 MB, giải nén 903 MB; số: giải nén / trong zip):
- `app/resources/vlc` 181 MB: `plugins` 139 / 62 (codec 49, gui 20 — `libqt_plugin.dll` 17, access 20, demux 11, access_output 5, stream_out 4…), `locale` 42 / 14, `vlc.exe`, `axvlc.dll`, `npvlc.dll`.
- `subai/llama-vulkan` 109 / 40 (`ggml-vulkan.dll` 42, `llama-connect.exe` 12, `llama-server-impl.dll` 10, `llama-common.dll` 9, 13 bản `ggml-cpu-*.dll`, nhiều công cụ không dùng: cli, bench, quantize, perplexity, tts…) và `subai/llama-cpu` 67 / 27 (gần như trùng bản vulkan trừ `ggml-vulkan.dll`).
- `subai/ffmpeg/ffmpeg.exe` 139 / 60 (BtbN master lgpl, bản đầy đủ).
- `subai/ytdlp` 125 / 68 (`deno.exe` 101, `yt-dlp.exe` 24).
- `runtime` 139 / 50 (`lib/modules` 105 vì `includeAllModules = true`, `ct.sym` 8).
- `subai/sherpa-dml` 42 / 18, `subai/sherpa` 24 / 9.
- Phần PlayerM (jar Compose, Skiko 17, icudtl 10, BouncyCastle 8…) khoảng 40 MB.

**Sáu cách (zip giảm / giải nén giảm), em khuyên làm 1–4 trong một lần (zip ~210 MB, giải nén ~450 MB):**
1. **Tải llama kèm gói Hy-MT3** (−66 / −176): llama chỉ dùng cho Hy-MT3, vốn là gói tải trong app; làm như gói `llama-cuda` (Models + `Tools.llamaServer` tìm trong thư mục mô hình). Rủi ro thấp. Có thể chỉ cần bản vulkan (có sẵn backend CPU) và bỏ các công cụ không dùng.
2. **Tải yt-dlp + deno khi cần** (−68 / −125): lần đầu mở link YouTube/trang web đợi ~1 phút; lợi thêm: luôn có yt-dlp mới nhất. Rủi ro thấp.
3. **Bỏ phần VLC không dùng** (−35 / −90): `locale`, `gui` (Qt, skins2), `lua`, `access_output`, `stream_out`, `mux`, `visualization`, plugin hiếm (vnc, dcp, srt, x265 encoder), `vlc.exe`, ActiveX/NPAPI; giữ mọi codec/demux/access/output; dựng lại `plugins.dat` bằng `vlc-cache-gen.exe` sau khi bỏ. Rủi ro thấp.
4. **JRE chỉ gồm module cần** (−20 / −60): tắt `includeAllModules`, khai `modules(...)` (java.desktop, java.net.http, jdk.httpserver, jdk.unsupported, jdk.crypto.ec, java.naming, java.sql nếu thư viện cần…); CI chạy `SubAI --check` và kiểm module. Rủi ro vừa (thiếu module chỉ lộ khi dùng tới tính năng).
5. **ffmpeg rút gọn** (ước −45~50 / −115~120): xem dưới.
6. **Bỏ `subai/sherpa` (CPU)**, dùng `sherpa-dml` cho cả CPU (−9 / −24). Lợi ít, để sau.
- RAM lúc chạy: không đáng lo — Hy-MT3 (llama-server) tự tắt khi rảnh (`HyMt` idle), SubAI chỉ mở khi dùng phụ đề AI.

**ffmpeg rút gọn của readerPM (Sơn hỏi 21/12 08:53):** readerPM nhánh `ffmpeg-build` chép công thức MDM (`tools/ffmpeg/build.sh` + `components.txt`, MDM commit ghi trong `MDM-COMMIT.txt`; ffmpeg 9.1, `--disable-everything` rồi bật từng phần). Release `ffmpeg` của readerPM chỉ có **bản Android arm64** (`ffmpeg-android.zip`, các `.so` cộng lại 18 MB) → không dùng thẳng cho Windows được. Nhưng `build.sh` **có sẵn đích `win64`** (llvm-mingw, TLS bằng Schannel của Windows, LGPL 2.1, ffmpeg.exe + DLL dùng chung, có cả ffprobe). Ước bản win64 ~15–20 MB thay cho 139 MB.
- Danh sách của MDM làm cho trình tải video, **thiếu những thứ PlayerM cần**: muxer `s16le` (SubAI xuất `-f s16le` qua pipe), filter `pan` (giọng kênh giữa phim 5.1), giải mã tiếng `dca` (DTS), `truehd`/`mlp`, `pcm_s24le`/`pcm_bluray`/`pcm_dvd`, `alac`, `wmav2`/`wmapro`; giải mã hình cho ảnh nhỏ `mpeg2video`/`mpeg1video`, `vc1`/`wmv3`, `msmpeg4`; demuxer `avi`, `asf`, `mpegps`, `dts`, `truehd`, `w64`. Mấy bộ mã hoá của MDM (openh264, vpx, lame, opus) PlayerM không cần → bỏ được (nhẹ thêm, dựng nhanh hơn).
- Cách làm khi Sơn chọn: chép `build.sh` của MDM sang PlayerM (giữ ghi công, GPL 3 của script MDM chỉ là công thức dựng, ffmpeg ra vẫn LGPL), viết `components.txt` riêng cho PlayerM (đọc tiếng cho SubAI, ảnh nhỏ, phụ đề có sẵn, HLS/http), workflow chạy tay một lần như `build-sherpa-dml.yml`, đăng release `ffmpeg-win` của repo PlayerM; `build-windows.yml` tải bản đó thay BtbN. Thử trên CI: đọc tiếng 5.1 DTS/AC3/AAC, ảnh nhỏ H.264/HEVC/MPEG-2/VC-1/AV1, xuất srt từ phụ đề MKV.

## 23. 21/12/2026 10:07 — Làm nhẹ: cách 1–4 + ffmpeg rút gọn — CHƯA DỰNG

Sơn: "Làm 1–4 kèm ffmpeg". Ước sau khi làm: zip ~170 MB (build-21: 400 MB), giải nén ~350 MB (903 MB). Chưa dựng, chưa thử.

### 23a. Đã làm
1. **llama-server tải kèm Hy-MT3:** `catalog.json` thêm gói ẩn `llama-vulkan` (zip b12939 Vulkan, 38 115 951 byte, sha256 c12b1deb…, giải nén vào `<dữ liệu>/models/llama-vulkan`); `hy-mt3` thêm `"requires": ["llama-vulkan"]` → máy đã có Hy-MT3 sẽ thấy Hy-MT3 "chưa tải" và bấm Tải chỉ tải thêm 38 MB. `Tools.llamaServer()` tìm bản đi kèm cũ trước, rồi gói `llama-vulkan` (có file `.unzipped`), dùng cho cả card lẫn CPU (HyMt chạy CPU bằng `--device none -ngl 0`; bản Vulkan có sẵn `ggml-cpu-*.dll`). `Models.transferSize()` giờ tính phần còn thiếu, kể cả gói bắt buộc. `/gpu` khi chưa có llama: lấy card theo Windows (`HyMt.windowsCards()`: PowerShell đọc registry lớp màn hình `{4d36e968…}`, `DriverDesc` + `HardwareInformation.qwMemorySize`) để vẫn chọn được card nghe tiếng (DirectML).
2. **yt-dlp + deno tải khi cần:** gói ẩn `ytdlp` (yt-dlp.exe và deno zip bản mới nhất, không ghim sha vì luôn lấy bản mới). `Web.resolve` ném `Web.NeedYtdlp` khi link là trang web mà chưa có yt-dlp; `WebSource.resolve` gọi SubAI tải gói (báo % ở thanh trạng thái) rồi thử lại. Đã thử tải gói qua SubAI trên Linux: 69 MB, `yt-dlp.exe.ok` + `deno…zip.unzipped`. Bản cũ có `subai/ytdlp` vẫn dùng.
3. **VLC gọn** (bước "Chuẩn bị VLC" trong `build-windows.yml`): xoá `locale`, `skins`, `lua/http`, `plugins/{gui,access_output,stream_out,mux,visualization,services_discovery}`, plugin x264/x265/schroedinger, SRT/VNC/DCP/DirectShow/thẻ TV, nhạc game (sid/gme/mod), `axvlc.dll`, `npvlc.dll`; chạy `vlc-cache-gen.exe` dựng lại `plugins.dat` (lỗi thì xoá để libvlc tự dò), rồi xoá `vlc-cache-gen.exe`, `vlc.exe`; in cỡ trước/sau; kiểm còn libvlc, avcodec, mkv, direct3d11, mmdevice.
4. **Bộ Java gọn:** `build.gradle.kts` bỏ `includeAllModules`, khai `modules(...)` (jdeps trên jar build-21 + module chạy ngầm: crypto.ec, crypto.mscapi, localedata, charsets, zipfs, accessibility, management, net, security.auth). `SubAI --check` (CI) kiểm có đủ module chạy ngầm.
5. **ffmpeg rút gọn:** `tools/ffmpeg/build.sh` (phỏng công thức MDM, chỉ đích win64 + `native` để thử), `tools/ffmpeg/components.txt` (133 dòng, mỗi dòng ghi việc cần: asr/hls/probe/thumb/subs; có `muxer s16le`, `filter pan`, DTS/TrueHD/WMA/PCM 24-bit, MPEG-2/VC-1…), `tools/ffmpeg/README.md`, workflow `.github/workflows/build-ffmpeg.yml` (chạy tay, Ubuntu, đăng release `ffmpeg-win` / `ffmpeg-win.zip`). `build-windows.yml` tải release đó vào `subai/ffmpeg` (ffmpeg.exe + DLL dùng chung), chưa có thì dùng BtbN như cũ; chạy `ffmpeg -version`.
- `build-windows.yml` bỏ tải llama-cpu, llama-vulkan, yt-dlp, deno.

### 23b. Đã kiểm / chưa kiểm
- Java (SubAI + core) biên dịch được (javac, java-api sherpa 2.0.4, jar build-21). Tải gói `ytdlp` qua SubAI chạy được.
- Tên thành phần ffmpeg: đối chiếu với ffmpeg 6.1 trong sandbox, chỉ khác tên hiện (mpegps = "mpeg", msmpeg4v3 = "msmpeg4", movtext = "mov_text"), tên trong configure đúng. Sandbox không vào được ffmpeg.org nên **chưa dựng thử ffmpeg**; `build.sh` tự báo dòng nào không bật được.
- **Kotlin chưa biên dịch** (WebSource, Actions). **Chưa chạy workflow nào.**

### 23c. Rủi ro cần xem khi Sơn thử
- Phim lạ không có ảnh nhỏ / không nghe được tiếng → thiếu một dòng trong `components.txt` (xem `subai.log` hoặc chạy `ffmpeg -i` của bản đi kèm), thêm dòng rồi chạy lại workflow ffmpeg.
- VLC không mở được một định dạng hiếm → plugin vừa xoá; trả lại bằng cách bỏ tên khỏi danh sách xoá.
- Lỗi "thiếu module" khi dùng một tính năng → thêm module vào `modules(...)`.
- Máy không có driver Vulkan: llama Vulkan vẫn chạy CPU (backend Vulkan nạp lỗi thì bị bỏ qua) — chưa thử.

### 23d. Việc kế tiếp
1. ~~Chạy trước workflow ffmpeg~~: đã chạy 21/12 (mục 23e).
2. Khi Sơn nói "build": ffmpeg-win phải có trước (nếu chưa có, build PlayerM vẫn chạy nhưng dùng ffmpeg đầy đủ), rồi "Build Windows (PlayerM)" → build-22. Xem log: cỡ VLC trước/sau, `ffmpeg -version`, `SubAI --check`.

### 23e. Đã dựng ffmpeg rút gọn (21/12/2026 10:23, Sơn: "Chạy ffmpeg ngay")
- Lần 1 (run 50720793923): biên dịch xong, bước kiểm báo 2 dòng không bật được: `muxer s16le` (tên trong configure là `pcm_s16le`, tên hiện là s16le) và `protocol hls` (ffmpeg 9.1 đã bỏ; HLS đọc bằng `demuxer hls`). Sửa `7fcb057`.
- Lần 2 (run 50721541911): **thành công**, đủ 132 thành phần, chỉ cần DLL của Windows. Release `ffmpeg-win` (pre-release) có `ffmpeg-win.zip` **5,7 MB**, giải nén **14,8 MB** (avcodec 9,9 MB, swscale 1,8, avformat 0,9, avutil 0,9, ffmpeg.exe 0,5, ffprobe.exe 0,2…) thay cho ffmpeg.exe BtbN 139 MB (60 MB trong zip).
- Chưa chạy thử ffmpeg.exe trên Windows: workflow dựng PlayerM chạy `ffmpeg -version`; Sơn thử ảnh nhỏ, phụ đề AI, phụ đề có sẵn.

### 23f. Dựng build-22 (21/12/2026 10:45, Sơn: "ok build")
- Không dựng lại sherpa-dml: release `sherpa-dml-v2.0.4` còn nguyên, workflow không đổi từ sáng (như lần build-21).
- Run 50723373629 (commit 8738c38) **thành công lần đầu**: VLC 180,6 → 81,4 MB (`vlc-cache-gen` chạy được, có `plugins.dat`), dùng ffmpeg rút gọn (`ffmpeg version 9.1` chạy trên Windows), `SubAI --check` qua (đủ module Java), llama null (đúng: không còn đóng kèm). Tự xoá build-18.
- `PlayerM-portable.zip` **156 MB** (build-21: 400 MB), giải nén **333 MB** (903 MB): runtime Java 99 MB (139), VLC 85, subai 80 (sherpa + sherpa-dml + ffmpeg 15), jar/DLL của app 68.
- Bộ Java chỉ giảm 40 MB (jdk.localedata và DLL của runtime còn lớn); muốn giảm thêm có thể chỉ giữ tiếng vi/en của localedata (jlink `--include-locales`), chưa làm.
- **Sơn cần thử:** mở phim (VLC gọn), ảnh nhỏ thư viện và phụ đề AI (ffmpeg rút gọn: thử phim MKV có DTS/AC3, phim 5.1), dịch phụ đề có sẵn, Hy-MT3 (bấm Tải trong Mô hình: tải thêm llama 38 MB), mở link YouTube lần đầu (tải yt-dlp + deno ~70 MB), chọn card nghe tiếng, Đo tốc độ nghe, kết nối PikPak/NAS (https, bộ Java gọn).

## 24. 21/12/2026 — Ý tưởng chờ bàn, học từ VoiceStudio — CHƯA LÀM

Sơn gửi https://github.com/debpalash/voicestudio (app lồng tiếng + nghe chữ chạy trên máy), 16:15 bảo "Ghi cả 4 ý". **VoiceStudio là AGPL-3.0** (đã xem README): chỉ học cách làm, tự viết lại, **không chép mã** vào PlayerM. Mô hình giọng mặc định OmniVoice là CC-BY-NC (phi thương mại). Phần lồng tiếng Việt cho phim: to và nặng, để sau.

1. **Tách giọng khỏi nhạc trước khi nghe** — trúng lỗi 18/12 (SenseVoice nghe sai/bỏ câu khi nhạc nền to) và việc "lọc nhạc" đã hoãn bên readerPM. Hiện có DPDFNet (lọc ồn từng câu, `Asr.Denoiser`). Hướng: mô hình tách nguồn (giọng / nhạc) chạy trước VAD; cần kiểm sherpa-onnx 2.0.4 có tách nguồn (Spleeter, UVR/MDX) qua Java API không, cỡ mô hình, tốc độ CPU/card (DirectML), và cho bật/tắt như DPDFNet.
2. **Lấy phụ đề có sẵn của link YouTube** — `yt-dlp -J` đã trả `subtitles` (người làm) và `automatic_captions` (YouTube tự tạo). Hướng: `Web.java` đọc hai trường đó; có phụ đề đúng tiếng thì tải .vtt/.srt, nạp vào VLC và/hoặc đưa vào chế độ "Dịch phụ đề có sẵn" (`SubFile`); chỉ không có mới cho AI nghe. Ra phụ đề ngay, không tốn sức máy.
3. **Nhận biết người nói** — gắn mỗi câu với người nói (A, B…) để Hy-MT3 / Gemini / Groq dịch xưng hô (anh, em, ông, cô…) nhất quán. Hướng: sherpa-onnx có phân người nói (speaker diarization: phân đoạn pyannote + nhúng giọng 3D-Speaker); cần đo tốn bao nhiêu CPU/thời gian trên phim dài, và cách đưa nhãn người nói vào lời nhắc dịch (câu nền đã có 3 câu trước trong `HyMt`).
4. **Bảng tên riêng khi dịch** — Sơn nhập tên nhân vật, địa danh một lần (theo phim hoặc theo thư mục bộ phim), bản dịch giữ đúng cách viết suốt phim. Hướng: lưu theo khoá phim/thư mục trong `%LOCALAPPDATA%\PlayerM`, đưa vào lời nhắc Gemini/Groq; với Hy-MT3 cần kiểm kiểu lời nhắc "can thiệp thuật ngữ" của Tencent Hy-MT. Có thể thêm nút "Lưu tên này" ngay trên câu phụ đề.

## 25. 21/12/2026 22:01 — Sửa sau lần Sơn thử build-22: card nghe tiếng, đo tốc độ, thư mục mô hình — ĐÃ DỰNG build-23

Sơn thử build-22 tối 21/12 (21:2x): bấm "Đo tốc độ nghe" thì SubAI văng (lỗi truy cập bộ nhớ trong `sherpa-dml\onnxruntime.dll` lúc mở SenseVoice trên card; `hs_err` cho thấy driver **Intel Iris Xe** được nạp, không phải RTX 2060 Sơn chọn), SubAI mở lại 8 lần; danh sách card chỉ có NVIDIA (lúc đó chưa tải gói llama-vulkan nên chỉ đọc được danh sách CUDA); Hy-MT3 thật ra chạy CUDA trên RTX 2060 nhưng log ghi "Vulkan". Theo mã nguồn onnxruntime 1.24.4, DML chọn card theo `EnumAdapters1(device_id)` của DXGI, cùng thứ tự với bản vá của mình, nên **chưa rõ vì sao rơi vào Intel** → thêm ghi log để lần sau thấy. 22:01 Sơn duyệt "Làm cả 6 việc".

### 25a. Đã làm
1. **Vá sherpa-dml lần 2** (`build-sherpa-dml.yml`): so tên card không phân biệt hoa/thường, ghi từng card DXGI ("adapter i: tên (N MB)") và card chọn vào `subai.log` (PlayerM truyền đường dẫn qua biến `PLAYERM_DML_LOG`); không khớp tên thì lấy card nhiều VRAM nhất. `VERSION.txt` thêm "· PlayerM patch 2". Đã thử áp bản vá vào `session.cc` của sherpa-onnx 2.0.4 trên máy Linux.
2. **Danh sách card luôn có cả Intel và NVIDIA**: `/gpu` của SubAI luôn gộp danh sách card của Windows (`HyMt.windowsCards()`), bỏ tên trùng.
3. **Đo tốc độ nghe chạy mỗi lượt trong tiến trình Java riêng** (`Bench.main`, cùng môi trường SubAI): card văng thì chỉ lượt đó báo "card làm văng (mã thoát N): mô hình này sẽ nghe bằng CPU", SubAI vẫn sống. Giới hạn: card 3 phút, CPU 6 phút (quá giờ thì bỏ lượt). Nút Dừng giết tiến trình đo ngay. Ghi log "đo tốc độ nghe · … bắt đầu" trước khi mở mô hình. Văng thì `hs_err_do_toc_do_<pid>.log` nằm cạnh `subai.log`. Các câu đã cắt ghi ra `cache\do-toc-do.pcm` cho tiến trình đo đọc.
4. **Mô hình làm văng card thì lần sau tự nghe bằng CPU** (`CardGuard.java`): trước khi mở trên card ghi `card-open-<gói>.txt` trong thư mục dữ liệu, nghe xong câu đầu thì xoá. SubAI mở lại mà file còn đó = lần trước văng → ghi vào `card-bad.json` (gắn với card đã chọn + bản sherpa-dml), lần sau mô hình đó nghe bằng CPU và log báo rõ. Đo tốc độ trên card chạy được thì gỡ mục đó. Đổi card hoặc dựng lại sherpa-dml thì tự thử lại card.
5. **Log Hy-MT3 ghi đúng CUDA / Vulkan / CPU** (`HyMt.start(..., kind)`).
6. **Chọn thư mục mô hình**: hộp Mô hình có dòng "Thư mục mô hình" + nút **"Đổi thư mục…"** (chọn thư mục) và **"Về mặc định"** (`%LOCALAPPDATA%\PlayerM\models`); chọn xong hỏi **"Chuyển mô hình sang"** (cùng ổ thì đổi chỗ, khác ổ thì chép có %, chép đủ và kiểm cỡ rồi mới xoá bản cũ; hỏng giữa chừng thì trả lại như cũ) hay **"Để nguyên"** (tải lại khi cần). Cài đặt (F5) có dòng thư mục mô hình + nút mở hộp Mô hình. Lưu ở Cài đặt khoá `modelsDir` (rỗng = mặc định). Llama (Hy-MT3), yt-dlp + deno, CUDA đi theo thư mục mới; SubAI nhận `--models` và tự mở lại khi thư mục đổi (`SubAi.hold` chặn mở lại trong lúc đang chuyển). Chỉ chuyển thư mục của các gói SubAI biết và `packs\`, file khác của Sơn trong thư mục không bị đụng.

Tệp: `build-sherpa-dml.yml`, `subai/CardGuard.java` (mới), `Asr.java`, `Bench.java`, `HyMt.java`, `Models.java`, `Server.java`, `data/Settings.kt` (`AppDirs.models()`), `data/SubAi.kt`, `data/WebSource.kt`, `data/ModelsMove.kt` (mới), `ui/AiDialogs.kt`, `ui/Dialogs.kt`.

### 25b. Đã kiểm / chưa kiểm
- Đã biên dịch thử toàn bộ Kotlin + Java trên Linux (gradle, JDK 21 thay 17 chỉ để thử): thành công.
- Đã chạy thử `Bench.main` (tiến trình đo) trên Linux: in dòng `BENCH {…}` đúng UTF-8.
- Chưa thử trên máy Windows: chọn card, đo tốc độ có văng, chuyển thư mục mô hình khác ổ.
- Rủi ro nhỏ: tắt PlayerM đúng lúc mô hình đang mở/nghe câu đầu trên card thì file đánh dấu còn lại → lần sau mô hình đó bị coi là "văng", nghe CPU. Gỡ bằng cách đo tốc độ trên card một lần (chạy được thì tự gỡ) hoặc xoá `card-bad.json`.

### 25c. Khi Sơn nói "build"
1. Chạy workflow **"Dựng sherpa-onnx DirectML (nghe tiếng bằng card)"** (đổi vì vá lần 2, ~20 phút), đợi xong, kiểm release `sherpa-dml-v2.0.4` có `VERSION.txt` ghi "PlayerM patch 2".
2. Rồi chạy **"Build Windows (PlayerM)"**. ffmpeg-win không đổi, không chạy lại.
3. Sau khi Sơn thử: đọc `subai.log` (dòng "DirectML: adapter …" và "DirectML: chọn …") để biết card nào thật sự được dùng.

### 25d. Đã dựng (21/12/2026, Sơn: "Dựng lại sherpa-dml" 22:15, "Build" 22:27 giờ VN)
- sherpa-dml vá lần 2: run 50831785925, thành công; release `sherpa-dml-v2.0.4` ghi "… · PlayerM patch 2", 17,7 MB.
- PlayerM **build-23**: run 50834091475, commit 2086e0b, zip 156 MB; log có tải sherpa-dml (VERSION.txt, onnxruntime.dll, sherpa-onnx-jni.dll) và "SubAI OK". Workflow tự xoá build-20.
- Chưa thử trên máy Sơn. Cần thử: danh sách card có cả Intel và RTX 2060; chọn RTX 2060 rồi "Đo tốc độ nghe" (xem có văng không, có báo "card làm văng" thay vì SubAI chết); `subai.log` có các dòng "DirectML: adapter …" và "DirectML: chọn …"; nút Dừng; đổi thư mục mô hình (Chuyển sang / Để nguyên / Về mặc định); log Hy-MT3 ghi CUDA.

## 26. 21/12/2026 23:17 — Sửa sau lần thử build-23: vá sherpa-dml đúng chỗ, tách nghe / dịch, dọn tiến trình sót — ĐÃ DỰNG build-24

Sơn thử build-23 (22:55–22:59, `subai.log` + ảnh Task Manager): log ghi "card chọn RTX 2060" nhưng **không có dòng "DirectML: …" nào**; Task Manager lúc đo: NVIDIA 0 %, Intel Iris Xe 40 %. Trên "card": SenseVoice, Zipformer và 4 Moonshine văng (mã thoát 1), Parakeet 4,3 giây, Haas-ja 3,7 giây, Qwen3 56 giây; trên CPU: 0,3–3,5 giây cho 6,2 giây tiếng. Sơn cũng không xoá được thư mục bản cũ (còn tiến trình chạy).

**Nguyên nhân:** `session.cc` của sherpa-onnx 2.0.4 có dòng `int32_t device_id = 0;` **hai lần**: trong `case Provider::kCUDA` (trước) và `case Provider::kDirectML` (sau). Bản vá lần 1 và 2 thay lần đầu tiên, tức là **dòng của CUDA**; DirectML vẫn luôn dùng card số 0 của DXGI, trên máy Sơn là Intel. Dòng "card chọn …" trong log chỉ là PlayerM ghi lựa chọn. Vậy mọi số đo "card" từ trước tới giờ là đo trên Intel; chưa biết RTX 2060 nghe nhanh hay chậm hơn CPU. 23:17 Sơn duyệt "Làm cả 3 việc".

### 26a. Đã làm
1. **Vá lần 3** (`build-sherpa-dml.yml`): chỉ thay `device_id` trong khối `case Provider::kDirectML` (tới lời gọi `OrtSessionOptionsAppendExecutionProvider_DML`), kiểm đúng một chỗ, và kiểm `PlayerMDmlDevice()` xuất hiện đúng 2 lần (định nghĩa + lời gọi); sai thì lần dựng tự hỏng. Đã chạy thử bước vá trên `session.cc` 2.0.4 trên Linux: dòng CUDA giữ nguyên, dòng DirectML đổi. Thêm bước kiểm chữ "most dedicated VRAM" có trong DLL. `VERSION.txt` ghi "PlayerM patch 3". Đo tốc độ: lượt card văng thì 20 dòng cuối tiến trình đo báo ra (lỗi sherpa-onnx / onnxruntime / Java) được ghi vào `subai.log` ("tiến trình đo báo: …").
2. **Tách nghe tiếng và Hy-MT3:** nghe tiếng **mặc định bằng CPU**; công tắc mới **"Nghe tiếng bằng card (thử)"** (Cài đặt khoá `aiAsrCard`, "1" = bật) trong bảng Phụ đề AI và hộp chọn card. Ô chọn card (`aiGpuCard`) giờ là card của Hy-MT3 (và của phần nghe khi bật công tắc). Hy-MT3 "Tự động" chạy CUDA trên RTX 2060 khi có gói llama-cuda. Lần đầu chạy bản mới, nếu card đang để "Chỉ CPU" (Sơn chọn để tránh lỗi nghe) thì đưa về "Tự động" để Hy-MT3 lại chạy card. Đo tốc độ nghe đo card theo ô chọn card, không theo công tắc: tiến trình đo tự dùng bản sherpa-dml + `PLAYERM_DML_ADAPTER` cho lượt card và bản sherpa thường cho lượt CPU (`Bench.inWorker`), nên SubAI nghe bằng CPU vẫn đo được card. `CardGuard` ghi/gỡ "văng" theo card đo.
3. **Dọn tiến trình:** `data/ProcGuard.kt`: SubAI vào một **Job Object** Windows có cờ KILL_ON_JOB_CLOSE (JNA, không có sẵn trong jna-platform nên khai báo riêng `CreateJobObjectW`, `SetInformationJobObject`, `OpenProcess`, `AssignProcessToJobObject`); llama-server và tiến trình đo SubAI mở cũng vào job; PlayerM thoát kiểu gì (đóng, văng, tắt trong Task Manager) thì Windows tắt hết. Chỉ SubAI vào job, PlayerM thì không (để trình duyệt, Explorer PlayerM mở không bị tắt theo). PlayerM ghi `subai.pid` trong thư mục dữ liệu; lần mở đầu tiên tắt SubAI cũ theo pid (chỉ khi là java.exe/javaw.exe) và llama-server có exe nằm trong thư mục mô hình. SubAI lúc mở cũng tắt llama-server sót (SubAI trước văng). `SubAi.stop()` không tắt kịp thì tắt cả cây.

Tệp: `build-sherpa-dml.yml`, `subai/Bench.java`, `subai/CardGuard.java`, `subai/HyMt.java`, `subai/Server.java`, `AiSubs.kt`, `data/SubAi.kt`, `data/ProcGuard.kt` (mới), `ui/AiPanel.kt`, `ui/AiDialogs.kt`.

### 26b. Đã kiểm / chưa kiểm
- Biên dịch thử Kotlin + Java trên Linux (gradle): thành công. Bước vá session.cc chạy thử trên Linux: đúng chỗ.
- Chưa thử trên Windows: Job Object (cấu trúc 144 byte, LimitFlags ở byte 16, lớp 9), dọn tiến trình sót, đo card RTX 2060 thật.
- Bản build-23 đang dùng trên máy Sơn có thể còn llama-server / java chạy sót: bản mới tự dọn llama-server trong thư mục mô hình; java.exe sót từ build-23 (chưa có subai.pid) thì Sơn tắt trong Task Manager hoặc khởi động lại máy.

### 26c. Khi Sơn nói "build"
1. Chạy workflow "Dựng sherpa-onnx DirectML (nghe tiếng bằng card)" (vá lần 3, ~20 phút), kiểm release ghi "PlayerM patch 3".
2. Rồi "Build Windows (PlayerM)". ffmpeg-win không đổi.
3. Sơn thử: bật thử "Nghe tiếng bằng card", đo tốc độ, xem `subai.log` có dòng "DirectML: adapter …" / "DirectML: … using adapter N NVIDIA…" và Task Manager NVIDIA có chạy; tắt PlayerM rồi xem còn java.exe / llama-server.exe không.

### 26d. Đã dựng (21/12/2026, Sơn: "Build" 23:22 giờ VN)
- sherpa-dml vá lần 3: run 50845214646, thành công (bước vá và bước kiểm DLL qua); release ghi "… · PlayerM patch 3", 17,7 MB.
- PlayerM **build-24**: run **50847633011**, commit 93efc56, zip 156 MB; log có "SubAI OK". Workflow tự xoá build-21.
- Chưa thử trên máy Sơn.

## 27. 21/12/2026 23:5x — Thử build-24 và tìm hiểu nghe tiếng bằng CUDA — CHƯA LÀM, chờ Sơn chọn

**Kết quả build-24 (Sơn gửi subai.log):** DirectML giờ chạy đúng RTX 2060 (adapter 1). Nhưng CPU vẫn nhanh hơn: Parakeet card 1,5 giây / CPU 0,9 giây cho 2,7 giây tiếng; Haas-ja 1,4 / 0,9; Qwen3-ASR 15,6 / 2,8. SenseVoice, Zipformer và 4 Moonshine vẫn văng trên RTX ở cùng chỗ `onnxruntime.dll+0x2c39a0` (lỗi của DirectML với các mô hình này, không phải do card Intel).

**Sơn hỏi nghe tiếng bằng CUDA (gói "Tăng tốc NVIDIA" dùng chung được không). Đã kiểm (chỉ tìm hiểu, chưa viết mã):**
- Gói `llama-cuda` có: `llama-b12939-bin-win-cuda-12.4-x64.zip` (375 MB) + `cudart-llama-bin-win-cuda-12.4-x64.zip` (391 MB) = `cudart64_12.dll` 0,6 MB, `cublas64_12.dll` 100 MB, `cublasLt64_12.dll` 474 MB (CUDA 12.4). Không có cuDNN, cuFFT.
- sherpa-onnx 2.0.4 bản CUDA trên Windows dùng onnxruntime **1.28.2** `onnxruntime-win-x64-gpu_cuda12` (dựng bằng CUDA 12.8). `onnxruntime_providers_cuda.dll` 497 MB (nén 319 MB). Nhập sẵn `cublasLt64_12`, `cublas64_12`, `cudart64_12`; nạp lúc chạy `cudnn64_9.dll` (cuDNN ≥ 9.5), `cufft64_11.dll`.
- Đối chiếu bảng xuất của DLL trong gói llama-cuda: **cublas và cublasLt 12.4 dùng chung được** (đủ hàm), **cudart 12.4 thiếu 4 hàm** (`cudaLibraryLoadData`, `cudaLibraryUnload`, `cudaLibraryGetKernel`, `cudaKernelSetAttributeForDevice`) → cần cudart 12.8 (≈1 MB).
- Phải tải thêm: cuDNN 9 (bản pip Windows 698 MB nén; giải nén ≈1,2 GB: engines_precompiled 525 MB, adv 230 MB, graph 100 MB, heuristic 97 MB, ops 90 MB…), cuFFT 11 (200 MB nén, 287 MB), onnxruntime CUDA (≈325 MB nén, 513 MB), JNI sherpa CUDA tự dựng (nhỏ). **Tổng ≈1,2 GB tải, ≈2 GB trên đĩa**, và cần có gói llama-cuda (767 MB) để dùng chung cublas.
- Mô hình int8 hiện dùng: phép lượng tử động (DynamicQuantizeLinear / MatMulInteger) chạy CUDA kém, một phần về CPU; muốn nhanh thật thường phải tải bản float32 (nặng gấp ~4). Chưa đo được tốc độ thật (không có máy Windows + NVIDIA ở đây).
- Ý kiến: mô hình nhỏ (SenseVoice, Parakeet, Zipformer, Moonshine) trên CPU đã nhanh hơn thời gian thật nhiều lần, CUDA chỉ bớt vài trăm mili giây. Chỉ Qwen3-ASR (CPU ≈ thời gian thật) có thể được lợi rõ. Đề nghị để nghe tiếng bằng CPU; CUDA làm sau nếu Sơn cần Qwen3 nhanh.

### 27a. Việc chờ gom vào đợt sửa sau (chưa làm, Sơn chưa duyệt)
- **Hy-MT3 mở chậm mà không báo gì:** build-24 lần mở 23:53:58 → "sẵn sàng (CUDA CUDA0)" 23:56:06 (2 phút 8 giây), trong khi build-23 lúc 22:55 chỉ ~13 giây. Lúc đó bảng Phụ đề AI ghi "dịch 0/18 · Dịch bằng Hy-MT3 trên máy" (chưa có tên card) nên Sơn tưởng kẹt. Sửa: hiện "Đang mở Hy-MT3 trên card…" khi `ensureServer` đang chạy, báo ngay khi một cách (CUDA / Vulkan) hỏng; cân nhắc giới hạn chờ mỗi cách (đang 3 phút).
- **Vì sao lần đó CUDA mất 2 phút (đã tìm, Sơn gửi llama-server.log):** đọc mô hình xong ở 0:04; khoảng chờ 2:04 nằm giữa "threadpool init" và "initializing, n_slots" (bước chạy thử, không phải đọc ổ); việc dịch đầu tiên chạy từ 2:08 và bị huỷ ở 3:52 chưa xong (huỷ từ phía PlayerM: phiên đóng / tua; giới hạn chờ của HyMt là 5 phút nên không phải hết giờ). Nguyên nhân: bản `llama-b12939-bin-win-cuda-12.4-x64` dựng không đặt `CMAKE_CUDA_ARCHITECTURES`, nên ggml dùng bộ mặc định `50-virtual 61-virtual 70-virtual 75-virtual 80-virtual 86-real 89-real 90-virtual` (CUDA 12.4): **RTX 2060 (sm_75) chỉ có PTX**, driver NVIDIA phải dịch lại mã CUDA lúc chạy (JIT) cho bước chạy thử và cho từng kiểu phép tính mới. Kết quả JIT nằm trong bộ nhớ đệm ComputeCache của driver, mặc định chỉ 256 MB, đầy thì bị xoá bớt nên có lần nhanh (13 giây, build-23) có lần chậm. Hướng sửa: (a) khi mở llama-server đặt `CUDA_CACHE_MAXSIZE=4294967296` và `CUDA_CACHE_PATH=<dữ liệu>\cuda-cache` (chỉ chậm lần đầu tiên); (b) nếu vẫn chậm: tự dựng `ggml-cuda.dll` b12939 với `CMAKE_CUDA_ARCHITECTURES` có `75-real` (đăng release riêng), hết JIT; (c) dòng "Đang mở Hy-MT3 trên card… (lần đầu có thể mất vài phút)".
- **Đường dẫn `llama-server.log`:** đang ghi vào thư mục cha của thư mục mô hình (`HyMt.start`), nên khi Sơn đổi thư mục mô hình (mục 25) file này nằm ngoài thư mục dữ liệu. Sửa: ghi vào thư mục dữ liệu SubAI (cạnh subai.log).

## 28. 22/12/2026 00:12 — Hy-MT3 mở nhanh hơn trên RTX 2060, báo "đang mở", nhật ký llama-server đúng chỗ — ĐÃ DỰNG build-25

Sơn duyệt ("Làm đi", 00:12 giờ VN) cách 1 và 2 ở mục 27a, kèm sửa chỗ ghi llama-server.log. Không làm cách 3 (tự dựng llama CUDA). Sơn không cần nút xoá bộ nhớ đệm.
1. **Bộ nhớ đệm CUDA 4 GB:** `HyMt.start` mở llama-server bản CUDA với `CUDA_CACHE_PATH=<dữ liệu>\cuda-cache` và `CUDA_CACHE_MAXSIZE=4294967296`. Đây là chỗ trên ổ C (không phải VRAM), dùng tới đâu chiếm tới đó; không tự xoá, không có nút xoá. Lần mở đầu tiên vẫn chậm ~2 phút (driver dịch mã cho sm_75), các lần sau nhanh.
2. **Báo đang mở:** trong lúc `ensureServer` chạy, tên bộ dịch thành "Hy-MT3 trên máy · đang mở trên card (CUDA)… lần đầu có thể mất vài phút" (Vulkan tương tự; CPU: "đang mở bằng CPU…"), hiện ở dòng trạng thái Phụ đề AI.
3. **llama-server.log** ghi vào thư mục dữ liệu SubAI (cạnh subai.log, `HyMt.dataDir` do Server đặt) thay vì thư mục cha của thư mục mô hình.

Tệp: `subai/HyMt.java`, `subai/Server.java`. Biên dịch thử trên Linux: thành công. Chưa thử trên Windows: khi Sơn thử, mở Hy-MT3 hai lần (lần 2 phải nhanh), xem thư mục `%LOCALAPPDATA%\PlayerM\cuda-cache` có file.

### 28a. Đã dựng (22/12/2026, Sơn: "Build" 05:25 giờ VN)
- Chỉ chạy "Build Windows (PlayerM)" (sherpa-dml, ffmpeg-win không đổi): run 50914056858, commit a384dc4, **build-25** zip 156 MB, log có "SubAI OK". Workflow tự xoá build-22.
- Cách thử: bật phụ đề AI, dịch sang Tiếng Việt bằng Hy-MT3; lần đầu "đang mở trên card…" ~2 phút; tắt phụ đề AI, đợi hơn 2 phút (llama-server tự tắt khi rảnh 2 phút) hoặc mở lại PlayerM; bật lại: phải mở trong vài giây; `%LOCALAPPDATA%\PlayerM\cuda-cache` có file.

## 29. 22/12/2026 06:21 — Dữ liệu portable, cuda-cache theo thư mục mô hình — ĐÃ DỰNG build-26, CHƯA THỬ

Sơn hỏi đổi thư mục có chuyển được cả `%LOCALAPPDATA%\PlayerM` không. Trả lời: trước giờ chỉ đổi được thư mục mô hình. Em đề xuất 2 cách, Sơn: "Thêm cả 2 đi".
1. **`cuda-cache` nằm trong thư mục mô hình** (`<mô hình>\cuda-cache`, `HyMt.cacheDir()`): đổi thư mục mô hình ("Chuyển sang") thì chuyển theo (`ModelsMove.packDirs` thêm `cuda-cache`). SubAI lúc mở (`HyMt.moveOldCache`): có `<dữ liệu>\cuda-cache` cũ thì đổi chỗ sang; khác ổ thì xoá (chỉ là bộ đệm, lần mở Hy-MT3 đầu lại chậm ~2 phút).
2. **Portable:** có thư mục `data` cạnh PlayerM.exe (và không có `data\turn-off.txt`) thì toàn bộ dữ liệu ở đó (`AppDirs.base`; `AppDirs.appRoot` = cha của cha `compose.application.resources.dir`). Đặt thuộc tính `playerm.data` cho lõi Java (`Nas.storeFile`, nas.json). SubAI nhận `--data` như cũ nên log, card-bad.json… theo luôn.
   - Cài đặt (F5) → "Thư mục dữ liệu": nút **"Lưu trong thư mục app (portable)"** / **"Về lại %LOCALAPPDATA%"**. Bấm chỉ ghi dấu `import-from.txt` (đường chỗ cũ) vào chỗ mới; **mở lại PlayerM** thì `DataMove.importIfAsked` (chạy trong `AppDirs.init`, trước khi đọc settings.json) chép mọi thứ trừ `models`, `cuda-cache`, `*.log`, `subai.pid`. Bản cũ để nguyên.
   - **Mô hình không chép** (nặng): nếu `modelsDir` trống và chỗ cũ có `models` thì trỏ `modelsDir` về `models` cũ (khỏi tải lại). Muốn chuyển thì dùng "Đổi thư mục…".
   - Tắt portable: `data` để nguyên, thêm `turn-off.txt` (mô hình có thể vẫn ở `data\models`, không đổi tên thư mục).
   - Khoá Gemini/Groq/PikPak, mật khẩu NAS mã hoá DPAPI theo tài khoản Windows: chép app sang máy khác phải nhập lại.
   - `main()` gọi `AppDirs.base` trước tiên.
- Tệp: `data/Settings.kt` (AppDirs), `data/DataMove.kt` (mới), `data/ModelsMove.kt`, `ui/Dialogs.kt`, `Main.kt`, `core/Nas.java`, `subai/HyMt.java`, `subai/Server.java`. SubAI biên dịch trên Linux; Kotlin chưa biên dịch (chỉ CI).
- Cách thử: F5 → "Lưu trong thư mục app" → đóng, mở lại → F5 phải ghi `...\PlayerM\data (portable…)`, cài đặt/NAS/PikPak còn nguyên; F5 → Thư mục mô hình: Đổi thư mục… → Chuyển sang ổ khác → `cuda-cache` đi theo.

## 30. 22/12/2026 06:40 — Phím thư viện, ô dán link, nút ←, kéo thả, một cửa sổ, giao diện đồng bộ — ĐÃ DỰNG build-26, CHƯA THỬ

Sơn hỏi (06:33) phím danh sách, ô dán link, nút lùi thư mục; em rà thêm 4 việc; Sơn duyệt 1–4 (06:40) và thêm: chuột phải chỗ khác trên hình phải mở lại menu; đổi các khung còn giao diện Windows/Swing cho đồng bộ.
1. **Phím** (`Shortcuts.kt`): **Ctrl+F6** tách / gắn lại danh sách (đổi tỉ lệ giờ chỉ Ctrl+F5); nhóm mới "Thư viện": **Alt+←** lùi thư mục, **Ctrl+R** làm mới, **Ctrl+F** hiện danh sách + đặt con trỏ vào ô tìm (tab Link: ô dán link). Tab và F6 vẫn hiện/ẩn danh sách. Trang Phím tắt thêm dòng chuột (Back, kéo thả, chuột phải).
2. **Tab Link:** ô dán link thay ô tìm ở đầu tab, Enter hoặc nút ▶ để phát (`actions.openLink`). Ctrl+V ngoài ô nhập vẫn dán và phát luôn; trong ô thì chỉ dán chữ. Referer vẫn ở hộp Mở link… (Ctrl+U).
3. **Nút ←** đầu dòng đường dẫn (mờ ở gốc), `AppState.goBack()`; **nút Back hông chuột** (nút 4, `isBackPressed`) khi trỏ trên danh sách. Bấm tên thư mục trên đường dẫn vẫn được.
4. **Kéo thả** vào cửa sổ chính (`window.contentPane.dropTarget`): video → phát (danh sách cùng thư mục, `Actions.playFile`); phụ đề khi đang phát → nạp; thư mục → thêm vào Trên máy và mở (`showFolder`). Cách vẽ native: thả lên ô video VLC có thể không nhận (ô native che), thả lên danh sách/thanh tiêu đề.
5. **Mở bằng PlayerM / nhấp đúp file** (`main(args)`, `data/SingleInstance.kt`): bản mở trước nghe cổng **127.0.0.1:47613**; bản mở sau gửi đường dẫn sang rồi thoát (cửa sổ cũ hiện lên trước và phát). Mở PlayerM lần hai không có file cũng chỉ đưa cửa sổ cũ lên. Cổng bị chương trình khác chiếm thì mở bình thường. `Actions.openPaths`.
6. **Chuột phải lần nữa khi menu đang mở** (`ContextMenu.kt`): bấm phải ra ngoài menu mà vẫn trong khung video (`MenuHost.rightClickArea`, PlayerPane đặt) thì menu mở lại tại chỗ mới; bấm trái / chỗ khác thì đóng như cũ.
7. **Giao diện đồng bộ:**
   - **Mọi hộp thoại** (`PmDialog`, 15 hộp): bỏ khung Windows trắng → không viền, thanh tiêu đề riêng 40 dp (biểu tượng, tên, nút ✕ đỏ khi trỏ), kéo được, Esc đóng, viền 1 dp.
   - **Hộp chọn file/thư mục kiểu PlayerM** (`ui/FilePicker.kt`, `AppState.pick`, `FilePickerHost` trong Main) thay FileDialog của Windows và JFileChooser của Swing ở: Mở video (F3/Ctrl+O), Mở thư mục (F2), Nạp phụ đề, Thư mục phim (hộp Thư mục), Đổi thư mục mô hình, Thêm gói .json, Dịch phụ đề có sẵn. Có ô đường dẫn (gõ + Enter), nút ↑, chỗ hay dùng (Máy tính = các ổ, Màn hình, Tải về, Video, Tài liệu, 4 thư mục phim đã thêm), lọc theo đuôi, nhấp đúp vào/mở, nhớ thư mục lần trước theo loại (Cài đặt `pick.<loại>`).
   - **Còn lại cố ý:** cách vẽ **native** (Cài đặt → "VLC vẽ trực tiếp") vẫn dùng khung cửa sổ Windows (đã tối màu) và menu Swing "PlayerM", vì ô video VLC native nằm trên mọi thứ Compose vẽ, menu Compose sẽ bị che. Có thể thử `compose.layers.type=WINDOW` (popup thành cửa sổ riêng) sau, nhưng menu phủ cả cửa sổ của PlayerM sẽ thành cửa sổ đục che video → phải viết lại menu cho chế độ này. Cách vẽ mặc định ("PlayerM vẽ hình") đã đồng bộ hết.
- Tệp: `Shortcuts.kt`, `AppState.kt`, `Actions.kt`, `Main.kt`, `ui/LibraryPanel.kt`, `ui/ContextMenu.kt`, `ui/PlayerPane.kt`, `ui/Dialogs.kt`, `ui/AiDialogs.kt`, `ui/FilePicker.kt` (mới), `data/SingleInstance.kt` (mới). **Kotlin chưa biên dịch** (chỉ CI): lần build kế có thể vỡ ở các tệp này — đọc log, sửa, build lại.
- Cách thử: Ctrl+F6, Alt+←, nút Back chuột, Ctrl+R, Ctrl+F; tab Link dán link + Enter; kéo một phim vào cửa sổ; chuột phải → menu → chuột phải chỗ khác trên hình; F3 / F2 xem hộp chọn mới; chuột phải một file .mkv → Open with → PlayerM.exe (khi PlayerM đang mở và khi đang tắt).

### 30a. Đã dựng (22/12/2026, Sơn: "Build" 06:53 giờ VN)
- Chỉ chạy "Build Windows (PlayerM)" (sherpa-dml, ffmpeg-win không đổi): run 50929561087, commit 3ebf502, **build-26** zip 156 MB, log có "SubAI OK". Kotlin biên dịch qua ngay lần đầu. Workflow tự xoá build-23.

## 31. 22/12/2026 11:04 — Rà lại mã build-26 — SƠN DUYỆT 11:10, ĐÃ SỬA (mục 32), CHƯA DỰNG

Sơn: "em kiểm tra hết 1 lượt, xem còn cần gì làm thêm không, app thì a chưa test được". Đọc mã, đối chiếu mã nguồn Compose 1.7.3 và JDK 17; không chạy được app Windows. "Chắc" = thấy rõ trong mã; "nghi" = phải thử.

**A. Lỗi của build-26**
1. **(chắc) Kéo thả không chạy.** `window.contentPane.dropTarget` không bao giờ nhận: `ComposeWindowPanel` (con của contentPane) có DropTarget riêng (ComposeSceneMediator) và từ chối. Thêm nữa `DropTarget` không có listener thì `dragEnter` đặt ACTION_NONE. Sửa: thay dropTarget của chính panel có sẵn dropTarget (cả cửa sổ chính và cửa sổ toàn màn hình) bằng `DropTarget(comp, ACTION_COPY, DropTargetAdapter, true)`, tự `acceptDrag/acceptDrop(ACTION_COPY)`. **Đừng dùng `Modifier.dragAndDropTarget`:** Compose nhận theo dropAction, kéo từ Explorer có thể là MOVE, có nguy cơ Explorer xoá file gốc.
2. **(chắc) Ctrl+F dùng một lần rồi thì mỗi lần danh sách hiện lại (Tab, thoát toàn màn hình) ô tìm giành con trỏ**, phím Space/mũi tên gõ vào ô. `focusSearch` không về 0. Sửa: về 0 sau khi lấy tiêu điểm; danh sách tách riêng thì đưa cửa sổ đó lên trước; đang toàn màn hình thì thoát ra.
3. **(chắc) Phím tắt "chết" sau khi gõ:** Enter ở ô link hoặc gõ ô tìm rồi bấm lên video, ô vẫn giữ tiêu điểm (`detectTapGestures` không lấy tiêu điểm) → `app.typing` = true. Danh sách tách riêng: `typing` của cửa sổ kia khoá luôn phím cửa sổ chính (mất tiêu điểm tạm thời Compose không báo). Sửa: bấm video / Enter / Esc thì `clearFocus`; `typing` chỉ tính cho cửa sổ chứa danh sách; PmField báo false khi bị gỡ.
4. **(chắc) Luôn nằm trên (Ctrl+T) thì hộp thoại và hộp chọn file nằm sau cửa sổ chính** (hộp mở ở tầng application, không có owner). Sửa: `alwaysOnTop` cho hộp khi onTop / toàn màn hình; mở giữa màn hình.
5. **(chắc) Đóng rồi mở lại ngay thì không thấy gì:** lúc `quit()` (SubAi.stop tới 3 giây) cổng 47613 vẫn nghe, bản mới gửi sang rồi thoát. Đúng lúc bật portable phải đóng / mở lại. Sửa: đóng cổng đầu `quit()`. Bên gửi `read()` không có hạn chờ (đã thử: treo mãi nếu bên kia không trả lời) → `soTimeout` 5 giây. (nghi) `toFront()` bị Windows chặn → bật/tắt alwaysOnTop.
6. **(chắc) Hộp chọn file đọc ổ trên luồng giao diện**, `isDirectory` của các lối tắt chạy lại mỗi lần vẽ: ổ mạng / NAS đã ngắt thì đơ. Sửa: đọc ở IO, nhớ kết quả.
7. **(chắc) Portable:** `writeText` không bắt lỗi (thư mục chỉ đọc → văng); một file bị khoá thì dừng chép cả phần còn lại mà không báo; bật portable trước khi SubAI bản mới chạy lần nào thì `%LOCALAPPDATA%\PlayerM\cuda-cache` cũ (tới 4 GB) bị bỏ lại. Hộp Cài đặt nên ghi: lên bản mới phải giải nén đè, hoặc chép `data` sang.

**B. Lỗi có từ trước**
8. **(chắc) Chỗ xem dở chỉ lưu khi đổi phim / đóng app:** máy tắt ngang hay app văng thì mất. `saveResume` lúc phim chưa mở xong (length = 0) còn xoá chỗ cũ. Sửa: lưu mỗi 30 giây; length <= 0 thì bỏ qua.
9. **(chắc) `settings.json` ghi đè thẳng**, tắt ngang lúc ghi là mất hết cài đặt. Sửa: ghi file tạm rồi đổi tên.
10. **(chắc) Bấm hai phim liền nhau**, phim lấy link chậm hơn thắng. Sửa: huỷ lần mở trước.
11. **(chắc) Ảnh nhỏ:** NAS rớt lúc lấy ảnh thì ghi "0" và không thử lại; ffmpeg treo ở `readNBytes` trước hạn 30 giây thì kẹt luôn. Sửa cả hai.
12. **(chắc) Đổi phim nhanh khi bật phụ đề AI** để lại phiên SubAI mồ côi tới 2 phút, tranh CPU. Sửa: huỷ giữa chừng thì đóng phiên vừa mở.
13. (nghi) Phim hết rồi bấm Space có thể không phát lại (VLC 3 cần stop trước play).

**C. Nên thêm nhỏ:** hộp Tới thời điểm (G) và Mở link: con trỏ vào sẵn ô, Enter chạy luôn; ghi "Ctrl+F6" trong menu.

## 32. 22/12/2026 11:10 — Sửa 14 mục của mục 31 — ĐÃ DỰNG build-27, thử tự động ở mục 36

Sơn: "ok em sửa 14 mục cho anh". Số theo mục 31:
1. `ui/FileDrop.kt` (mới): thay DropTarget của khung Compose bên trong, chỉ nhận ACTION_COPY; cửa sổ chính và cửa sổ toàn màn hình.
2. `focusSearch` về 0 sau khi lấy con trỏ; Ctrl+F thoát toàn màn hình, đưa cửa sổ danh sách tách riêng lên trước.
3. `Shortcuts.handle(…, typing)`: "đang gõ" tính theo từng cửa sổ (chính: chỉ khi danh sách không tách; toàn màn hình: không bao giờ). Enter / Esc trong ô, hoặc bấm vào video thì thôi gõ. `PmField` báo mất tiêu điểm khi bị gỡ.
4. `LocalDialogTop`: hộp thoại alwaysOnTop khi "luôn nằm trên" hoặc toàn màn hình; mở giữa màn hình.
5. `SingleInstance.release()` đầu `quit()`, `SubAi.hold = true`; chờ trả lời tối đa 6 giây; đưa cửa sổ lên bằng alwaysOnTop một nhịp.
6. `FilePicker`: đọc đĩa ở luồng nền, "Đang đọc…", quá 3 giây thì mở thư mục nhà.
7. `DataMove`: file bị khoá thì bỏ qua và đếm (`failed`, báo lúc mở), lỗi ghi báo ra; `HyMt.moveOldCache` dọn cả cuda-cache cạnh thư mục mô hình cũ; Cài đặt ghi cách lên bản mới khi portable.
8. Lưu chỗ xem dở mỗi 30 giây; phim chưa mở xong (length 0) thì không đụng.
9. `writeSafely` (file tạm rồi đổi tên) cho settings.json, pikpak.dat; file hỏng thì giữ bản `settings-hong.json`.
10. `openJob` / `linkSeq`: chỉ mở phim bấm sau cùng (cả link web).
11. `Thumbs`: lấy hỏng thì lần sau thử lại (dọn cả file "0" cũ); hạn 30 giây chạy song song với đọc.
12. `AiSubs.runSession`: gửi /session không huỷ được giữa chừng, đổi phim thì đóng phiên vừa mở.
13. `ended`: phim hết, bấm Space thì mở lại từ đầu.
14. Hộp G và Mở link: con trỏ sẵn, Enter chạy; menu ghi Ctrl+F6.
15. **Tìm thêm khi chạy thử:** build-26 mở phim bằng PlayerM lúc app đang mở thì **mất file**: `readLines()` của Kotlin đóng luôn socket nên bên nhận không trả lời và không gọi `onOpen`. Sửa bằng `lineSequence().toList()`.

Kiểm tra: tải kotlinc 2.0.21 từ GitHub (được phép) biên dịch cả mã cũ (đã dựng được) lẫn mã mới không có thư viện Compose rồi so lỗi: chỉ khác các lỗi do thiếu Compose, các file không phải giao diện không có lỗi mới. Chạy thật trên Linux: SingleInstance (gửi file, đang đóng, cổng bị giữ) và DataMove (bỏ mô hình, file hỏng vẫn chép tiếp). SubAI biên dịch được. **Kéo thả, tiêu điểm, hộp thoại chỉ thử được trên Windows.**
Cách thử: như mục 29, 30, thêm: Ctrl+F rồi bấm lên video, bấm Space; Ctrl+T rồi F5; kéo phim vào cửa sổ và vào lúc toàn màn hình (kiểm file gốc còn nguyên).

## 33. 22/12/2026 — SubAI mượt hơn: học từ player mã nguồn mở, đã đo — SƠN DUYỆT 11:21, ĐÃ LÀM CẢ 7 (mục 34)

Sơn: "xem các player opensource… hiện giờ mình đang chú trọng vào cái SubAI, a muốn SubAI thật mượt". Đọc mã LLPlayer (C#, **GPL-3: chỉ học ý, không chép mã**), diễn đàn VLC, và mã SubAI. Đo trên máy ảo 2 nhân, không card (máy Sơn nhanh hơn, tỉ lệ thì tương tự).
1. **Hiện từng câu dịch ngay khi xong** (Hy-MT3): giờ gửi 8 câu, chờ đủ cả 8 mới hiện. Dùng `stream: true`, cứ gặp `|||` là ghi câu đó. Đo: câu đầu 3,8 giây thay vì 16,9 giây, tổng thời gian như cũ. Câu cần gấp (sát hình) thì gửi lô nhỏ trước.
2. **Tua thì bỏ lô đang dịch dở** (LLPlayer cũng huỷ khi tua xa): giờ `stop` chỉ xét `closed`. Dùng `HttpClient.sendAsync` rồi huỷ; đo: llama-server dừng ngay khi ngắt kết nối, câu mới xong sau 2,1 giây. Gemini gửi 50 câu, Groq 30: sau khi tua cũng nên gửi lô nhỏ trước.
3. **Đồng hồ phụ đề:** VLC 3 báo giờ ~250 ms một lần nên phụ đề hiện trễ / giật tới 1/4 giây. Nội suy theo đồng hồ máy × tốc độ giữa hai lần báo (VLC 4 cũng làm vậy) trong `AiSubs.poll`/`render`.
4. **Giờ của câu theo mô hình:** đoạn nói dài bị cắt thành nhiều câu, giờ chia theo số chữ. SenseVoice trả giờ từng chữ (`getTimestamps`, `getTokens`). Đo một clip: lệch 0,4–0,9 giây. Dùng cho mọi mô hình có trả giờ, không có thì chia như cũ.
5. **Nhường CPU cho phim:** file trên máy / NAS thì SubAI nghe cả phim một mạch, chiếm tới 6 luồng. Đặt SubAI và tiến trình con ưu tiên thấp (BELOW_NORMAL), và khi đã nghe trước xa (> 5 phút) thì nghỉ xen kẽ.
6. **Mở Hy-MT3 song song với bộ nghe:** giờ chỉ mở khi đã có câu đầu tiên. Mở ngay khi bật phụ đề AI (đo ở đây mở mất 34 giây). Có thể mở sẵn SubAI khi PlayerM mở nếu lần trước dùng phụ đề AI.
7. **Đổi mô hình nghe giữa chừng không xoá chữ đang có:** `redoAhead` xoá mọi câu phía trước nên phụ đề mất một lúc. Giữ câu cũ tới khi câu mới tới chỗ đó.
Ngoài phần mượt, LLPlayer còn: danh sách câu bên cạnh (bấm câu để tua tới), OCR phụ đề hình, tra từ.

## 34. 22/12/2026 11:21 — SubAI mượt hơn: làm 7 việc của mục 33 — ĐÃ DỰNG build-27, thử tự động ở mục 36

Sơn: "làm 7 việc luôn".
1. **Hiện từng câu dịch:** `Mt.translate(…, Each)`; `HyMt.run` đọc `stream: true`, gặp `|||` là báo câu đó. `Session.Line.draft` = bản tạm (không lưu cache / .srt); lô xong đếm đủ số câu mới thành bản chắc, lô hỏng / bỏ dở thì xoá bản tạm. Gemini, Groq, máy chủ AI vẫn trả cả lô.
2. **Tua thì bỏ lô đang dịch:** `Net.send` (sendAsync, hỏi `stop` mỗi 100 ms, huỷ = ngắt kết nối), `Net.Stopped`; `Session.trGen`, `dropBatchIfFar`. Gemini: chỉ bỏ lúc đang chờ lượt, lời gọi đã gửi thì để xong (tốn lượt/ngày). Lô đầu sau khi mở / tua tối đa 8 câu (`urgentBatch`). Thêm: phim đang chạy thì bỏ qua câu sẽ trôi mất trước khi dịch xong (`firstMs`), câu đó dịch sau; đã dịch trước hơn nửa mức (5/10 phút) thì gom đủ lô mới dịch.
3. **Đồng hồ mịn:** `player/SmoothClock.kt`, `VideoPlayer.smoothTime()`; vòng hiện phụ đề 50 ms (trước 120).
4. **Giờ theo chữ:** `Asr.Heard.tokens/times`, `Session.times/spokenAt` (khớp theo chữ cái; lệch số chữ hay giờ lùi thì chia theo số chữ như cũ). Qwen3-ASR, Moonshine có thể không trả giờ → như cũ.
5. **Nhường CPU:** `ProcGuard.adopt` đặt BELOW_NORMAL cho SubAI (ffmpeg, llama-server theo); `Session.rest`: phim đang chạy (`&playing=1` trong /session/cues) và đã nghe trước > 5 phút thì nghỉ bằng thời gian vừa làm.
6. **Mở sẵn:** `Mt.warm()` mở llama-server ngay lúc mở phiên; `AiSubs.prepare()` mở SubAI sau 2,5 giây nếu lần trước có dùng (`aiUsed`). Phiên còn mở thì llama-server rảnh 10 phút mới tắt (trước 2 phút).
7. **Đổi mô hình nghe không mất chữ:** câu cũ thành `Line.old`, mô hình mới nghe tới đâu thay tới đó (`dropOld`); không dịch, không lưu câu cũ.
8. **Tìm thêm:** Hy-MT3 đôi khi dịch cả câu hướng dẫn vào phụ đề → `HyMt.bad` coi bản dịch dài bất thường là hỏng, dịch lại.

**Đo (Linux 2 nhân, SenseVoice thật, phim thử 10 phút tiếng Anh; % = thời gian có tiếng nói mà câu trên hình đã có bản dịch):**
| llama-server giả lập | Lúc | Cũ | Mới |
|---|---|---|---|
| 0,3 giây/câu | mở phim (40 giây đầu) | câu đầu 12,0 s · 72% | 7,4 s · 85% |
| 0,3 giây/câu | tua 6:00 (30 giây) | 1,2 s · 96% | 1,0–1,9 s · 93–97% |
| 1,5 giây/câu | mở phim | 23,5 s · 43% | 12,6 s · 70% |
| 1,5 giây/câu | tua 6:00 | 20,1 s · 28% | 6,1 s · 78% |
| 4,5 giây/câu | tua 6:00 | không kịp · 0% | 13,4 s · 56% |
Hy-MT3 thật trên CPU 2 nhân (6–10 giây/câu): cả cũ lẫn mới đều không theo kịp phim, không kết luận được gì; chạy đúng và không chậm đi. Đồng hồ: sai nhiều nhất 260 ms → 20 ms (giả lập). Giữ câu cũ và giờ theo chữ: thử bằng lớp thử nhỏ. Chưa thử đổi sang Parakeet / Haas-ja thật.
Cách thử: bật phụ đề AI + Hy-MT3 trên RTX 2060, tua xa vài lần; xem dòng "giây/câu"; phim 4K vừa phát vừa nghe có giật không.
Công cụ thử (không nằm trong repo): kotlinc 2.0.21 từ GitHub để bắt lỗi cú pháp; mô hình SenseVoice và Hy-MT3 chạy được trên Linux.

## 35. 22/12/2026 — Ý cải thiện tổng thể từ player mã nguồn mở — SƠN CHỌN 1, 2, 3, 6 (làm ở mục 36); 4, 5, 7 chưa làm

1. **Phim 4K nhẹ hơn:** cách vẽ mặc định nhận khung hình gốc RV32 (4K = 33 MB/khung, chép 2 lần, đo ~6 ms/khung ở máy thử) rồi mới thu nhỏ. `getBufferFormat` trả cỡ khung đang hiện (tối đa cỡ màn hình) để VLC thu nhỏ trước. Chụp ảnh (Ctrl+E) vẫn lấy từ VLC cỡ gốc.
2. **Ảnh xem trước trên thanh tua** (MPC-HC, mpv thumbfast): có sẵn ffmpeg; MPC-HC chỉ bật cho file trên máy.
3. **Danh sách câu phụ đề AI bên cạnh phim,** bấm câu để tua tới, tìm chữ (LLPlayer).
4. **Bỏ qua đoạn mở đầu / kết** (mpv SmartSkip): theo chương; không có chương thì theo chỗ im lặng.
5. **Tìm phụ đề trên mạng** (MPC-HC, OpenSubtitles.com): cần tài khoản riêng, có hạn mức mỗi ngày.
6. **Chỉnh cỡ, vị trí, màu phụ đề AI** (giờ cố định 22/16).
7. **Mục "Xem gần đây"** (mpv memo): đã lưu chỗ xem dở nhưng chưa có danh sách.
Phim HDR: chưa biết cách vẽ mặc định có bị nhạt màu không; MPC-HC có chuyển HDR → SDR. Nhờ Sơn thử một phim HDR rồi tính.

## 36. 22/12/2026 12:20 — Thử build-27 trên Windows; phim 4K, ảnh xem trước, danh sách câu, kiểu chữ — ĐÃ DỰNG build-29, thử ở mục 37

Sơn: "em build thử phần đã sửa và tự chạy test, xong rồi làm tiếp 1 đến 4".

### 36a. Kết quả thử build-27 (run 50980642207, 19/26 đạt)
- **Đạt:** mở app, một cửa sổ, Ctrl+F rồi bấm phim rồi Space, ẩn / hiện danh sách, Cài đặt nằm trên khi "luôn nằm trên", hộp chọn file, G nhập giờ, kéo thả (hiệu ứng Copy, file gốc còn nguyên), Enter toàn màn hình, đóng rồi mở lại ngay, SubAI và llama-server ưu tiên thấp, đóng app không sót tiến trình, bản portable.
- **Không đạt:**
  1. Đang toàn màn hình mà cửa sổ khác lên trước thì cửa sổ phim biến mất, chỉ còn ở thanh tác vụ. Kéo theo 3 mục trượt nữa (hộp thoại trên toàn màn hình, phát lại, nhớ chỗ xem dở).
  2. Space ngay sau khi mở: có thể do cửa sổ chưa nhận bàn phím.
  3. "Có câu dịch": nghe 37 câu, dịch 0 câu trong ~25 giây. Có thể do CPU 2 nhân quá chậm, chưa chắc.
  4. Tải Silero VAD báo "Không đổi tên được … .part".
- Thấy thêm: cửa sổ ~1010 px thì nút cuối thanh điều khiển bị cắt. Đo CPU: phim 720p 105% một nhân, 374 MB; phim 4K 184% (hết máy), 1023 MB.

### 36b. Đã sửa
- Toàn màn hình (`Main.kt`): cửa sổ không viền phủ kín màn hình thay cho `WindowPlacement.Fullscreen`. Nguyên nhân "độc quyền bị thu nhỏ" là suy đoán từ ảnh chụp, **bản kế mới biết đúng không**.
- `SingleInstance.allowForeground()`: chuyển quyền lên trước cho bản đang chạy.
- `Models.java`: khoá theo gói, hai lượt tải chung một gói thì chờ nhau.
- Thanh điều khiển rút gọn khi hẹp hơn 900 / 700 px; cửa sổ đầu tiên không to hơn màn hình; hộp chọn file bỏ thư mục hệ thống và thư mục dấu chấm.

### 36c. Việc 1–4
1. **Phim 4K:** `player/FrameSize.kt`, VLC thu khung về cỡ màn hình trước khi vẽ (3840×2160 → 1920×1080 trên màn hình Full HD; màn hình 4K giữ nguyên).
2. **Ảnh xem trước thanh tua:** `Thumbs.preview` bằng ffmpeg, chỉ file trên máy / NAS, tắt được trong Cài đặt.
3. **Danh sách câu:** `ui/CueList.kt`, Alt+E hoặc nút "Câu"; ô tìm, bấm câu để tua. SubAI thêm `/session/all`.
4. **Kiểu chữ:** `SubStyle.kt`, `Dlg.SubLook`; Alt+PgUp / PgDn cỡ, Alt+↑ / ↓ vị trí, Alt+Home về mặc định.

### 36d. Đã kiểm / chưa kiểm
- Đã: mã Java biên dịch được; cú pháp Kotlin so với bản trước chỉ thêm lỗi thiếu thư viện Compose; phép tính cỡ khung; tách ảnh từ file 4K 133–196 ms (Linux).
- **Chưa:** chưa dựng, nên cả 36b và 36c chưa chạy lần nào trên Windows. Bộ thử đã thêm bước cho các phần này, cũng chưa chạy.
- Còn xem: `PlayerM.exe` cũng hiện ưu tiên BELOW_NORMAL trong lần thử, chưa rõ do máy GitHub hay do app.

## 37. 22/12/2026 15:12 — Dựng build-29, thử trên Windows, sửa tiếp — PHẦN SỬA CHƯA DỰNG

### 37a. Kết quả thử build-29 (Sơn: "dựng build-29"; run thử 51008717634 và 51011705703)
- **Đạt:** toàn màn hình không còn mất cửa sổ, hộp thoại nằm trên, kéo thả trong toàn màn hình; phim hết bấm Space phát lại; ảnh xem trước thanh tua; danh sách câu, bấm câu để tua; Alt+PgUp, Alt+↑ được lưu; Hy-MT3 dịch 32/36 câu và hiện lên hình; portable; đóng app không sót tiến trình.
- **Phim 4K:** CPU 184% → 77–125% một nhân (hai lần đo), RAM 1023 → 688–778 MB. Máy thử 2 nhân, không card.
- **Không đạt, lỗi của app:** Space ngay sau khi mở phim từ Windows; ô Tìm nhanh (Ctrl+K) để phím lọt ra ngoài (Enter thành toàn màn hình, chữ thành phím tắt). Ở lần thử đầu, một lô Hy-MT3 dịch xong mà mất hết.
- **Chưa thử được:** hộp Kiểu chữ, nhớ chỗ xem dở khi tắt ngang, đóng rồi mở lại (lần hai; lần đầu đạt): kẹt theo lỗi ô Tìm nhanh.
- Lần thử đầu, khi vừa phát vừa chạy AI hình bị xám / nhoè vài giây; lần hai các ảnh đã xem không thấy. Đoán là CPU 2 nhân quá tải, VLC bỏ khung. Theo dõi trên máy Sơn.

### 37b. Đã sửa, chưa dựng
1. `HyMt.one`: bản dịch có dòng trống là mô hình dịch cả câu hướng dẫn (hay gặp khi câu đầu là "Please…"), chỉ lấy đoạn cuối. Dựng lại được ở máy Claude với đúng câu đó.
2. `Net.Stopped.done`: bị ngắt lúc dịch lại câu hỏng thì vẫn giữ các câu tốt của lô.
3. `Shortcuts.handle`: ô Tìm nhanh đang mở thì coi như đang gõ chữ.
4. `Main.kt focusInside`: đưa bàn phím vào phần Compose thay vì khung cửa sổ. Nguyên nhân là suy đoán (cửa sổ đã ở trước mà phím không ăn), bản kế mới biết chắc.
5. Thanh điều khiển dưới 460 px (cửa sổ nhỏ, mở cả hai danh sách): chỉ còn nút phát, CC, AI, Câu, ☰, ⛶.

Đã kiểm: Java biên dịch được, cú pháp Kotlin. Mục 1 chạy với Hy-MT3 thật trên Linux (22/12 16:05, lô bắt đầu bằng câu "Please…", 5 lượt): 30/30 câu tốt, không lượt nào phải dịch lại. Mục 2 chạy với Hy-MT3 thật, ngắt đúng lúc dịch lại câu hỏng: giữ được 2 câu tốt trong lô 3 câu, câu hỏng để dịch sau (phần `Session` ghi lại vào phụ đề chưa thử riêng). Chưa chạy trên Windows.

## 38. 22/12/2026 16:14 — Kế hoạch build-30 — PHẦN A ĐÃ VIẾT, PHẦN B CHỜ SƠN CHỌN, CHƯA DỰNG

Sơn: "em nghiên cứu build 30 dần đi nhé, gồm làm những gì liệt kê ra".

**A. Chắc chắn có (đã viết trên main, mục 37b):** Space sau khi mở từ Windows; ô Tìm nhanh; Hy-MT3 mất lô / lẫn câu hướng dẫn; thanh điều khiển khi rất hẹp.

**B. Đề nghị thêm, chờ Sơn chọn:**
1. **Bảng tên riêng khi dịch** (mục 24 ý 4). Đã thử với Hy-MT3 thật, 4 câu/lô, 2 lượt mỗi tiếng: không có bảng tên đúng 4/6 (Trung) và 0/6 (Anh) mỗi lượt; có bảng đúng 6/6 cả 4 lượt, số câu vẫn đủ 4/4. Lời nhắc đặt trước lời nhắc dịch: tiếng Trung `参考下面的翻译：\n<gốc> 翻译成 <dịch>\n…\n\n`, tiếng khác `Refer to the following translations:\n<gốc> is translated as <dịch>\n…\n\n`. Chỉ đưa vào các tên có mặt trong lô (ngữ cảnh 3072 token). Gemini / Groq thêm cùng bảng vào lời nhắc (chưa thử). Lưu theo thư mục phim. Chưa thử tiếng Nhật, Hàn; chưa thử chung với phần câu nền (`background`).
2. **Phụ đề có sẵn của link YouTube** (mục 24 ý 2). `Web.java` đã chạy `yt-dlp -J`, chỉ cần đọc thêm `subtitles` / `automatic_captions`. Chưa thử.
3. **Nút Bỏ qua mở đầu / kết theo chương** (mục 35 ý 4). Mới có số chương, cần đọc thêm tên và giờ chương từ VLC.

**C. Kiểm trong build-30:** hộp Kiểu chữ, nhớ chỗ xem dở khi tắt ngang (bộ thử build-29 bị kẹt); `PlayerM.exe` có tự chạy ưu tiên thấp không (mã chỉ hạ SubAI, nghi do máy GitHub).

**D. Không đưa vào build-30:** "Xem gần đây" (Sơn tạm dừng); tìm phụ đề trên mạng; tách giọng khỏi nhạc (API Java của sherpa-onnx 2.0.4 không có, phải tự nối); nhận biết người nói (API có `OfflineSpeakerDiarization`, chưa đo CPU); nghe tiếng bằng CUDA.

## 39. 22/12/2026 16:26 — Ý thêm cho build-30 từ player mã nguồn mở — CHỜ SƠN CHỌN, CHƯA VIẾT

Sơn: "tìm hiểu thêm các open source player xem mình có thể cóp nhặt gì thêm để build bản 30". Đã xem README / nhật ký thay đổi của LLPlayer (GPL-3), uosc (LGPL-2.1), Haruna (GPL-3), mpv, asbplayer (MIT), ffsubsync (MIT), alass, intro-skipper của Jellyfin (GPL-3), Screenbox. Chỉ lấy ý, tự viết; mã MIT mới được chép kèm ghi nguồn.

**Nên làm:**
1. **Giữ màn hình sáng khi đang phát** (Haruna 1.5). PlayerM chưa có lệnh nào chặn; VLC chỉ chặn trong phần cửa sổ video riêng, còn cách vẽ mặc định của PlayerM tự nhận khung hình → nhiều khả năng màn hình tắt giữa phim. Sửa: `SetThreadExecutionState(ES_CONTINUOUS | ES_DISPLAY_REQUIRED | ES_SYSTEM_REQUIRED)` bằng JNA lúc phát, bỏ lúc dừng; phải gọi trên cùng một luồng. Chưa thử.
2. **Nhảy về câu phụ đề trước / kế, lặp lại một câu** (mpv `sub-seek`, asbplayer). Có sẵn giờ câu của phụ đề AI. Phím phải chọn: Ctrl+←/→ đã dùng cho tua 30 giây.
3. **Vạch chương trên thanh tua** (uosc) và bỏ qua mở đầu / kết theo tên chương (Haruna, mpv SmartSkip): gộp với mục 38 B3.
4. **Lăn chuột trên thanh tua để tua; chuột phải vào tốc độ / âm lượng để về mặc định** (uosc).
5. **Lặp đoạn A–B** (mpv).

**Để sau:** tự khớp giờ phụ đề ngoài bị lệch (cách của ffsubsync: chia 10 ms, so chỗ có tiếng nói với chỗ có chữ; đã có Silero VAD và câu AI nghe được để làm mốc); tua nhanh đoạn không có lời thoại (asbplayer).

**Không nên:** nén tiếng "chế độ ban đêm" (bộ lọc compressor không ăn khi gọi qua libVLC từ 2.2 tới 3.x, lỗi VLC #24640); dò mở đầu phim bộ bằng dấu vân âm thanh (cần ffmpeg có Chromaprint, ffmpeg rút gọn của mình không có); đọc chữ phụ đề hình (OCR).

## 40. 22/12/2026 16:39 — Viết sẵn cho build-30 — ĐÃ VIẾT, CHƯA DỰNG, CHƯA CHẠY TRÊN WINDOWS

Sơn: "uh em viết code sẵn đi, chưa dựng, để a test rồi có gì a lại bảo để bỏ thêm vào".

### 40a. Đã viết
1. **Giữ màn hình sáng:** `data/KeepAwake.kt` (`SetThreadExecutionState`, một luồng riêng vì Windows nhớ theo luồng). Đang phát: máy không ngủ, màn hình không tắt; cửa sổ thu nhỏ: chỉ giữ máy không ngủ; dừng hay đóng: bỏ.
2. **Theo câu phụ đề AI** (`Actions.cueJump`, `cueRepeat`): **Home** = về đầu câu đang nói, bấm trong 1,5 giây đầu câu thì về câu trước; **End** = câu kế; **R** = lặp câu, bấm R lần nữa / nhảy câu / tua chỗ khác / đổi phim thì thôi. Chỉ với phụ đề AI đang bật (VLC 3 không cho biết giờ câu của phụ đề có sẵn). "Dừng chờ phụ đề khi tua" bỏ qua khi chỗ tới đã có câu.
3. **Chuột** (`ui/Wheel.kt`): lăn trên thanh tua = 5 giây mỗi nấc; lăn trên âm lượng / tốc độ = đổi; chuột phải = về 100% / 1x. `AppState.wheelOver` để khung video không đổi âm lượng theo. Chuột phải lên thanh trượt không còn kéo thanh.
4. **Bảng tên riêng khi dịch:** SubAI `Names.java`, `Mt.names(...)` cho Hy-MT3, Gemini, Groq, máy chủ AI; chỉ gửi tên có mặt trong lô (tối đa 12). Hộp `Dlg.NameTable` (bảng AI → "Tên riêng…", hoặc menu Phụ đề AI), có các câu quanh chỗ đang xem để bôi đen chép tên. Lưu `names` trong settings.json theo thư mục phim (máy, NAS, PikPak); link web và phim ở gốc PikPak theo từng phim. Bộ nhớ đệm của phim ghi bảng đã dùng: đổi bảng thì **chỉ câu có tên đó** dịch lại, rồi lưu lại file .srt. Chỉ khi dịch sang tiếng Việt; không áp cho Phụ đề AI của PikPak.

### 40b. Đã kiểm
- Bảng tên với Hy-MT3 thật (đúng tên / số lần, không bảng → có bảng): Trung 8/12 → 12/12, Anh 0/12 → 12/12, Nhật 0/12 → 12/12, Hàn 0/12 → 12/12, Trung kèm câu nền 7/9 → 9/9. Chỉ là vài câu tự soạn.
- SubAI thật từ đầu tới cuối (phụ đề .srt 6 câu, 4 phiên): thêm bảng thì 4 câu có tên dịch lại, 2 câu kia giữ nguyên; mở lại không dịch lại gì; đổi một tên thì đúng 2 câu dịch lại; file .srt lưu lại theo bảng mới.
- Nhảy câu / lặp câu: chạy mã trích từ `Actions.kt` với trình phát giả lập.
- **Chưa:** Gemini, Groq, máy chủ AI với bảng tên (không có khoá ở đây); mọi phần giao diện Kotlin chưa biên dịch với Compose (mạng ở đây chặn kho Maven), nên lần dựng tới có thể lỗi biên dịch, đọc log rồi sửa.
- Bộ thử `tools/wintest/test.py` đã thêm: `powercfg /requests` lúc phát / dừng, lăn chuột trên thanh tua, Home / End / R. Chưa chạy.

## 41. 22/12/2026 22:30 — Sơn thử build-29: Hy-MT3 chạy Vulkan thay vì CUDA — ĐÃ SỬA, CHƯA DỰNG

- **Log của Sơn:** 22:25:38 mở phim, bật Hy-MT3, bắt đầu mở CUDA; 22:26:45 đổi phim → "llama-server CUDA không chạy: Đã dừng" → 22:27:00 "sẵn sàng (Vulkan)". Gói llama-cuda có đủ, thấy card CUDA0. cuda-cache mới có 5 file (đang dịch mã lần đầu thì bị ngắt).
- **Nguyên nhân:** `HyMt.ensureServer` coi việc phiên cũ bị đóng (đổi phim, đổi cài đặt phụ đề AI) là CUDA hỏng, thử tiếp Vulkan rồi giữ luôn cho tới khi llama-server tắt.
- **Sửa:** bị ngắt vẫn mở cho xong, phiên mới chờ rồi dùng tiếp; chỉ bỏ khi phiên mới chọn kiểu chạy khác (`want`). Hạn chờ mở CUDA 3 → 6 phút (đã đo 2 phút 8 giây lần đầu).
- **Đã thử trên Linux** với llama-server giả "CUDA" mở chậm: đổi phim lúc đang mở → phim sau chạy CUDA, chỉ mở một lần; đổi sang "Chỉ CPU" lúc đang mở → bỏ ngay. Chưa thử trên RTX 2060.
- Cách tránh ở build-29: đóng PlayerM, mở lại một phim, bật Hy-MT3 rồi không đổi phim / cài đặt phụ đề AI tới khi có chữ Việt.

### 41b. 22:31–22:37 — Mở lại vẫn ra Vulkan, cả máy rất chậm — ĐANG TÌM, CHƯA RÕ NGUYÊN NHÂN
- Log: mở phim 22:31:10, Haas-ja sẵn sàng sau 75 giây (lần trước 10 giây); CUDA quá hạn chờ 3 phút lúc 22:34:21 ("mở quá lâu"), cuda-cache không thêm file nào; Vulkan mở 76 giây (lần trước 15 giây), dịch 2,7–7,9 token/giây. Task Manager: Intel Iris Xe 97 %, RTX 2060 0 %.
- Chưa biết cái gì chiếm máy (chưa có ảnh CPU). Đã loại: ảnh nhỏ thư viện (xong từ 22:31), giao diện không có hình động chạy mãi lúc phát phim. Nghi: giải mã / vẽ phim trên Intel, cộng việc SubAI và llama-server chạy ưu tiên thấp (từ build-27) nên bị đói CPU khi máy đầy. Có bằng chứng rồi mới sửa ưu tiên.
- Đã nhờ Sơn: ảnh Task Manager xếp theo CPU, và chạy `llama-bench` bản CUDA lúc PlayerM đóng (nạp đầy cuda-cache, đo tốc độ RTX 2060).
- **22:43 `llama-bench` CUDA lúc PlayerM đóng:** RTX 2060 đọc 1704 token/giây, viết 98 (±29); cuda-cache từ 5 lên 13 file. Card và gói CUDA tốt. Còn chờ Sơn mở lại PlayerM xem có lên CUDA không.
- Máy Sơn là **PC**, phim lúc bị chậm là **4K**. PlayerM không chọn card để vẽ (`skiko.gpu.priority` chưa đặt), nên có thể đang vẽ bằng Intel: nghi giải mã 4K + thu nhỏ khung trên CPU + vẽ trên Intel. Chưa có bằng chứng, chờ ảnh Task Manager. Thử không cần dựng: Windows > Cài đặt > Màn hình > Đồ hoạ > PlayerM.exe > Hiệu suất cao.

### 41c. 22:47 — Đã rõ: phim 4K giải mã bằng CPU ở cách vẽ "PlayerM vẽ hình"
- Ảnh Task Manager (phim 4K, phụ đề AI bật): CPU 97 %, riêng tiến trình PlayerM.exe **59 %**, 2 GB RAM; **Video Decode 0 % ở cả Intel lẫn RTX**; Intel 3D 94 % (vẽ khung hình); RTX 3D gần 0 %.
- Nguyên nhân: cách vẽ `direct` dùng libVLC video callbacks (vmem); VLC 3 khi đó không giải mã bằng card (diễn đàn VideoLAN t=148022 cũng báo vậy). Có từ khi có cách vẽ này, không phải lỗi mới của build-29. Mục 170 đã ghi "4K nên dùng cách native". Hệ quả: SubAI và llama-server (ưu tiên thấp) đói CPU.
- Lần này CUDA đã lên: bật 22:46:27, sẵn sàng 22:47:44 (77 giây, vì CPU đầy). llama-bench nạp cuda-cache có tác dụng.
- Đã nhờ Sơn thử Cài đặt → "VLC vẽ trực tiếp" (phụ đề AI hiện bằng marquee của VLC). Bộ thử GitHub chưa thử cách này.
- **Hướng sửa hẳn, chờ Sơn chọn, chưa viết:** VLC tự vẽ trong khung native (giải mã bằng card), giao diện và phụ đề AI vẽ ở một cửa sổ trong suốt nằm trên. Việc lớn, phải thử trên Windows (di chuyển / đổi cỡ cửa sổ, toàn màn hình, chuột, bàn phím, kéo thả). Cách khác cần thử: ép `avcodec-hw=d3d11va` với vmem (chưa biết có chạy không).
- **22:52 Sơn đổi sang "VLC vẽ trực tiếp", cùng phim 4K:** CPU 97 % → **26 %**, Video Decode (Intel) 0 → 13 %, Intel 3D vẫn 93 %. Xác nhận nguyên nhân. Intel 3D cao chưa rõ do VLC vẽ 4K hay do thứ khác (`wallpaper32.exe`, có thể là hình nền động, đang chạy): chờ Sơn xem Intel 3D khi đóng PlayerM.

## 42. 22/12/2026 22:57 — "VLC vẽ trực tiếp": không thấy phụ đề AI trên hình — ĐÃ SỬA, CHƯA DỰNG

- Sơn: phim 4K mượt hơn khi VLC vẽ; Hy-MT3 CUDA 0,2 giây/câu, 68/68 câu; chữ có trong Danh sách câu nhưng không hiện trên hình.
- **Nguyên nhân (Sơn xác nhận 23:04: bấm Alt+PgUp lên 250% thì thấy chữ, vẫn nhỏ và lỗi font):** cỡ marquee đặt cứng 26 điểm ảnh **của phim**, sát đáy. Dựng lại bằng libVLC 3.0 trên Linux với đúng chuỗi lệnh: chữ có vẽ, nhưng trên khung 2160 chỉ cao ~24 điểm ảnh.
- **Sửa** (`VideoPlayer.setOverlayText`, `overlayStyle`): cỡ = 4,8 % chiều cao phim (build-29 ở 250 % mới được 3 % trên phim 4K) × cỡ chọn, cách đáy theo "Kiểu chữ", màu theo dòng trên (marquee chỉ một màu), dấu % được thoát. Thử trên Linux: 1 dòng, 2 dòng, câu dài tự xuống dòng, ký hiệu %: hiện đúng. Chưa thử trên Windows. Bộ thử thêm bước `t_native`.
- **Lỗi font (23:04):** không phải phông chữ mà là bảng mã. JNA 5.14 trên Java 17 / Windows gửi chuỗi theo bảng mã Windows; thử với đúng JNA 5.14 và `file.encoding=windows-1252`: "Anh ấy đã ở đâu vậy?" → "Anh ?y ?? ? ??u v?y?", chữ Nhật → toàn "?". Sửa: `jna.encoding=UTF-8` ở dòng đầu `main()`; thử lại thì đúng. Có lợi thêm: đường dẫn phụ đề có dấu khi "Nạp phụ đề từ file", tên luồng tiếng / phụ đề đọc từ VLC. Chưa thử trên Windows.

## 43. 22/12/2026 23:07 — Thử ép VLC giải mã 4K bằng card ở cách "PlayerM vẽ hình" — CHỜ SƠN CHẠY FILE THỬ

Sơn: chia build-30 / build-31 được, "nhưng thử ép trước". **Chưa dựng build-30 cho tới khi có kết quả này hoặc Sơn nói "build".**
- Mã VLC 3.0.21: không có cửa sổ thì d3d11va / dxva2 vẫn tự mở card được. Bộ chuyển từ card ra bộ nhớ (`d3d11_surface.c`) chỉ ra **I420 / YV12 / NV12 với phim 8-bit, I420_10L / P010 với phim 10-bit**, và không đổi cỡ. PlayerM đang xin RV32.
- Log trên Windows của GitHub (không card): phim 8-bit xin RV32 thì VLC tự nối card → I420 → RV32; phim 10-bit xin RV32 hiện "chain error: Too high level of recursion" (cả khi giải mã bằng CPU). Nghi phim 4K của Sơn là HEVC 10-bit nên rơi về CPU.
- `tools/hwtest/` (thu.ps1, THU.bat): so `none / any / d3d11va / dxva2` × `RV32 / I420 / NV12 / P010` trên hai đoạn 4K tự tạo, ghi hình/giây, CPU, card giải mã, vào `ket-qua.txt`. Dùng libvlc của PlayerM. Workflow `test-hw.yml` chỉ để kiểm file thử chạy được.
- Nếu P010 / NV12 giải mã được bằng card: PlayerM phải tự đổi YUV sang màu lúc vẽ (shader của Skia), và xin đúng cỡ gốc.

### 43a. 23:29 — Sơn chạy lần 1: mọi cách đều CPU, vì lệnh ép bị ghi đè
- Máy Sơn: i7-1165G7 (NUC), màn hình **3840×1600 @143 Hz đang chạy bằng card Intel**, RTX 2060 không nối màn hình nào.
- Đoạn 4K 30 hình/giây tự tạo: H.264 8-bit 10–12 % CPU, HEVC 10-bit 17–25 %. PlayerM chiếm 59 % với phim của Sơn: chưa rõ phim đó bao nhiêu hình/giây và dạng gì, và phần chép / vẽ khung chiếm bao nhiêu.
- **Nguyên nhân gốc:** `libvlc_video_set_callbacks` tự đặt `avcodec-hw=none` cho trình phát (lib/media_player.c, 3.0.21), đè tham số `--avcodec-hw` của libVLC. Đặt ở **tuỳ chọn của từng phim** (`:avcodec-hw=…`) thì thắng: log trên Windows của GitHub cho thấy VLC tìm "d3d11va" và mở thiết bị D3D11; không có card thì tự về CPU, phim vẫn chạy.
- Thấy thêm (máy GitHub 4 nhân, HEVC 10-bit 4K): xin RV32 chỉ 17 hình/giây, xin NV12 / P010 được 30 → bước đổi sang RV32 trên CPU cũng nặng.
- Đã gửi Sơn `thu.ps1` bản 2. Chờ kết quả.

### 43b. 23:41 — Lần 2: ÉP ĐƯỢC. Đã đưa vào PlayerM, CHƯA DỰNG
Kết quả trên máy Sơn (đoạn 4K 30 hình/giây tự tạo, xin RV32 như PlayerM):

| Phim | CPU giải mã | d3d11va, RV32 | d3d11va, NV12 / P010 | dxva2 |
|---|---|---|---|---|
| H.264 8-bit | 12 % CPU | 7 % (28,1 hình/giây) | 4 % | 6–8 % |
| HEVC 10-bit | 23 % | 10 % (27,4) | 5 % (27,5) | **0 hình/giây, đứng** |

Card giải mã là Intel Iris Xe (Video Decode ~13 %). Chưa đo với phim thật và chưa đo trong PlayerM.
- **Mã:** `VideoPlayer.open` thêm `:avcodec-hw=d3d11va` theo từng phim; Cài đặt có ô "Giải mã phim bằng card đồ hoạ" (`hwDecode`, mặc định bật). Không dùng dxva2.
- **Cỡ khung:** lấy hình từ card thì VLC không thu nhỏ được cùng lúc ("Failed to create video converter" khi xin 1920×1080), nên lần hỏi cỡ đầu trả cỡ gốc; VLC hỏi lại (card không nhận phim) thì về `FrameSize.fit`.
- Bớt một lần chép khung: chép thẳng vào bộ nhớ của Skia (`peekPixels().addr`).
- **Chưa:** biên dịch với Compose, chạy trên Windows, xem màu / HDR. Bước sau nếu vẫn nặng: xin NV12 / P010 rồi đổi màu bằng shader Skia (CPU còn 4–5 %).
- Intel 3D trên 90 % vẫn chưa rõ: màn hình 3840×1600 143 Hz chạy bằng Intel.
- **Máy Sơn gần như chắc là NUC11PHKi7C** (i7-1165G7 + RTX 2060 6 GB, có NucSoftwareStudioService; chưa xác nhận): theo trang hỗ trợ ASUS và bài thử của NUC Blog, HDMI và mini DisplayPort phía sau nối RTX 2060, hai cổng Thunderbolt (USB-C) nối Intel. Màn hình đang chạy bằng Intel → chắc đang cắm USB-C. Đã chỉ Sơn chuyển sang mini DisplayPort.

### 43c. 23:56 — Màn hình Sơn chuyển sang RTX 2060
- Cắm qua đầu chuyển Mini DP → HDMI: chạy bằng RTX, tối đa 75 Hz (Sơn sẽ mua dây Mini DP → DP 1.4 để có 144 Hz).
- build-29, phim đang phát, **phụ đề AI TẮT** (Sơn 23:57, phim mượt hơn trước): CPU 63 % ở 4,1 GHz, Intel 3D 1 % (trước 93 %), RTX 3D 31 %, Video Decode 0 %. **Không so thẳng với 97 % lúc 22:47 được**, vì lúc đó phụ đề AI đang bật; lúc đó riêng PlayerM 59 %, nên phần CPU của phim gần như chưa giảm. Cái chắc chắn đổi là phần vẽ chuyển từ Intel sang RTX.
- **Mốc để so với build-30:** cùng phim, phụ đề AI tắt, màn hình cắm RTX: CPU 63 %, Video Decode 0 %.

## 44. 23/12/2026 — Dựng build-30 và thử tự động — ĐÃ DỰNG, SƠN CHƯA THỬ

Sơn nói "Build" lúc 23:58 ngày 22/12. Run 51116539060, commit 3bdbe10, thành công ngay lần đầu (SubAI OK). Release `build-30`.

### 44a. Bộ thử trên Windows (run 51117819812): 34/35 mục đạt
- Hai lỗi của build-29 đã hết: Space ngay sau khi mở phim từ Windows, phím lọt ra ngoài ô Tìm nhanh.
- Lần đầu kiểm được: giữ màn hình sáng khi phát và thôi khi dừng; lăn chuột trên thanh tua không đổi âm lượng; hộp Kiểu chữ và Alt+PgUp / Alt+↑ lưu lại; tắt ngang vẫn nhớ chỗ xem.
- Xem ảnh: Home về đầu câu, End tới câu kế; "VLC vẽ trực tiếp" hiện phụ đề AI hai thứ tiếng, đủ dấu, cỡ đọc được.
- Hy-MT3: 32/37 câu có bản dịch lúc đóng app.
- Máy này không có card: chỉ biết phim 720p và 4K vẫn phát được khi ép d3d11va mà không có card. **Chưa kiểm:** giải mã bằng card thật, màu / HDR, CUDA, bảng tên riêng qua giao diện, phím R (chỉ có một ảnh lúc 9 giây).

### 44b. Mục hỏng: đóng app khi đang bật phụ đề AI, sau 8 giây vẫn còn tiến trình PlayerM.exe — CHƯA RÕ NGUYÊN NHÂN
- SubAI và llama-server đã tắt, chỉ còn PlayerM.exe (2 tiến trình: trình mở và app).
- Thêm `tools/wintest/quit.py` + `test-quit.yml` (đầu vào `tag`, `kieu`): đo thời gian thoát, quá 5 giây thì in luồng.
- Kiểu cơ bản, 15 lần mỗi bản: build-30 thoát 0,5–2,6 giây (run 51120802668), build-29 0,5–1,2 giây (run 51120821579).
- Lặp đúng chuỗi thao tác của bộ thử trên build-30, 16 lần: 0,9–4,6 giây (run 51123048717, 51123077212). Không lần nào bị lại, nên chưa có luồng để xem. Không biết là treo hẳn hay chỉ chậm quá 8 giây.
- Bộ thử chính giờ tự in luồng nếu gặp lại. Đề nghị cho build-31, **chưa viết, chờ Sơn**: chốt chặn trong `quit()`, quá khoảng 6 giây chưa thoát thì tự tắt hẳn.

### 44c. Nhờ Sơn thử
Cùng phim 4K, tắt phụ đề AI, "PlayerM vẽ hình", màn hình ở RTX. Mốc của build-29: CPU 63%, Video Decode 0%, RTX 3D 31%.

## 45. 23/12/2026 05:28 — Sơn: "rà lại xem còn lỗi gì, nhất là lỗi giao diện" — ĐÃ SỬA, CHƯA DỰNG

Sơn kể: mở khung phụ đề AI (chuột phải), sang cửa sổ Claude đọc hướng dẫn, quay lại thì không thao tác được, hoá ra kẹt ở khung đó.

### 45a. Đã tái hiện trên build-30 (chạy bằng Wine, mục 45c)
- **Hộp thoại không có cửa sổ chủ** (`AppDialogs` gọi ngoài `Window`): bấm lại PlayerM, hay sang chương trình khác rồi về, là hộp chìm ra sau. Ở "VLC vẽ trực tiếp" khung AI là hộp thoại nên dính lỗi này nặng nhất: có lần vừa mở đã chìm.
- **Khung AI ở "PlayerM vẽ hình"** giữ chuột cả cửa sổ: cú bấm đầu ở chỗ khác bị nuốt. Khung không có nút ×. Menu chuột phải cũng vậy khi sang cửa sổ khác rồi về.

### 45b. Đã sửa
- `Dialogs.kt PmDialog`: tự tạo `ComposeDialog(owner, MODELESS)`, chủ là cửa sổ chính hoặc cửa sổ toàn màn hình (`LocalDialogOwner`); hộp chọn file thuộc về hộp thoại đã gọi nó. Mở giữa cửa sổ chủ, không quá màn hình. Đóng thì trả bàn phím về chủ. **Không gọi `window.requestFocus()`** trong hộp: Esc sẽ không tới Compose.
- Khung AI: `focusable = false` (bấm ra ngoài thì đóng và cú bấm vẫn có tác dụng), nút ×, Esc đóng khung trước rồi mới thoát toàn màn hình, cao vừa cửa sổ, có thanh cuộn. Toàn màn hình: đang mở khung thì thanh điều khiển không tự ẩn (trước đây 3 giây là khung biến mất). "Dịch phụ đề có sẵn…" và "Nhập khoá" đóng khung trước khi mở hộp.
- Menu chuột phải và Tìm nhanh tự đóng khi sang cửa sổ khác (`CloseOnLeave`); menu cuộn được khi cửa sổ thấp; Tìm nhanh bớt dòng cho vừa.
- Toàn màn hình: Tab / nút Thư viện trước đây ẩn danh sách mà không thấy gì, thoát ra mới biết mất; giờ thoát toàn màn hình và hiện danh sách. Chuột nằm trên thanh điều khiển thì thanh không ẩn.
- Cài đặt cao hơn (560×780), mọi hộp có thanh cuộn (trước đây nút Lưu bị khuất mà không biết là cuộn được).
- Cửa sổ nhỏ: mở cả hai danh sách thì hai cột hẹp lại; chữ "Toàn màn hình" bị cắt ở 900–960 dp thành ⛶.
- Chú thích nút ẩn khi nút biến mất. Kéo thanh trượt mà nhả chuột ở cửa sổ khác thì kết thúc kéo (**chưa thử được**).

### 45c. Thử tại chỗ bằng Wine (không tốn phút Actions) — `tools/wine/`
- Lấy thư viện Compose từ `PlayerM-portable.zip` của build mới nhất, biên dịch thật bằng `kotlin-compiler-embeddable-2.0.21` (trong `/opt/gradle*/lib`) + `/tmp/kotlinc/lib/compose-compiler.jar`, ~30 giây: `bien-dich.sh`, `ghep.sh`. Bắt được lỗi biên dịch Compose trước khi dựng.
- Chạy: `apt install wine xvfb openbox xdotool`; môi trường sạch (`w.sh`, thiếu `env -i` thì Wine chết "free(): invalid pointer"); font đổi tên thành Segoe UI trong `/usr/local/share/fonts`; `SKIKO_RENDER_API=SOFTWARE`; **`hwDecode` = "0"** (Wine sập ở d3d11va). `explorer /desktop=pm,1280x900` cho màn hình kiểu Windows, `W.java` đọc thứ tự cửa sổ.
- Đường dẫn trong các script trỏ vào `/tmp` của phiên này, phải sửa lại khi dùng.
- Kết quả bản sửa: khung AI, menu, Esc, Space, trả bàn phím đều đạt (17 mục), build-30 hỏng ở các mục đó. Wine xác nhận hộp thoại đã có chủ là cửa sổ PlayerM.
- **Chưa chắc:** Wine không giữ hộp nằm trên cửa sổ chủ như Windows (8 mục báo hỏng vì vậy, hoặc vì Wine không chuyển phím vào cửa sổ toàn màn hình). Windows có luật này sẵn, nhưng phải thử lại trên Windows thật.
- `tools/wintest/gui.py` + `test-gui.yml` viết để thử việc này trên Windows, **chưa chạy lần nào**, chỗ bấm nút AI phải đo lại.

### 45d. GitHub Actions bị chặn
Run 51186915605 (test-gui) không khởi động: "recent account payments have failed or your spending limit needs to be increased". Riêng PlayerM tháng 12 đã chạy khoảng 269 phút, máy Windows tính gấp đôi; trong đó 58 phút là lượt đo thoát app đêm 22/12 (mục 44b). Chưa rõ các repo khác dùng bao nhiêu. Sơn xem Billing & plans. Từ nay thử bằng Wine trước, chỉ dùng Actions khi dựng và thử lượt cuối.

## 46. 23/12/2026 06:59 — Repo sang public, dựng build-31 — ĐÃ DỰNG, SƠN CHƯA THỬ
- Sơn đổi repo sang public ("em chạy đi"). Actions chạy lại được ngay.
- build-31: run 51203502047, commit afe9690.
- `test-gui.yml` (run 51204106337), lần đầu chạy trên Windows thật: 18/18. Xác nhận chỗ Wine không kiểm được: bấm cửa sổ chính hay sang chương trình khác rồi về, hộp thoại vẫn nằm trước, cả ở "VLC vẽ trực tiếp". Trong đó 3 mục chỉ là chụp ảnh để xem bằng mắt; đã xem ảnh khung AI, menu, cửa sổ nhỏ, toàn màn hình, đều đúng.
- `test-windows.yml` (run 51204109838): 33/33. Mục "đóng app không sót tiến trình" lần này đạt; lỗi ở mục 44b vẫn chưa rõ nguyên nhân.
- **Chưa kiểm:** giải mã bằng card thật, màu / HDR, CUDA (chờ máy Sơn).
- Email Gmail của Sơn nằm trong thông tin tác giả của commit đầu be44000 (GitHub tự gắn khi tạo repo). **Sơn chốt 23/12 07:35: tạm không cần xoá, để nguyên.** Nếu sau này đổi ý: phải viết lại lịch sử main, các tag và nhánh `claude/project-thread-1tu44o`.

## 47. 24/12/2026 11:17 — So với file bàn giao "dịch và nghe AI" của readerPM — SƠN DUYỆT 11:24, ĐÃ LÀM Ở MỤC 48

Sơn gửi file `HANDOFF-dich-va-nghe-AI.md` (phiên readerPM viết 24/12 11:05): "so với code hiện tại của mình rồi nói anh biết cần sửa gì. Bàn với anh trước". Mã mẫu: repo `PrimoGin/readerPM`, nhánh `claude/project-thread-4u05yu`, `Gemini.java`, `Groq.java`, `AutoSub.java` (`hearNano`, `nanoPass`, `scriptLang`, `voteNano`), `ModelPack.java` (`NANO`); HANDOFF bên đó mục 15ap–15as.

### 47a. Gemini: chỗ mã PlayerM đang sai hoặc thiếu (`subai/Gemini.java`)
| # | Hiện tại | Phải là |
|---|---|---|
| 1 | Trả `[]` hoặc thiếu câu (mã 200): `parse` trả `""`, Session coi là đã dịch, câu mất bản dịch và **lưu luôn vào bộ nhớ phim** (đã chạy thử `parse`) | thiếu quá nửa: nghỉ mô hình 10 phút, đưa mô hình khác; câu còn thiếu để `null` cho hỏi lại, có giới hạn số lần |
| 2 | 5xx, quá tải, 429 theo phút: ném lỗi, Session chờ rồi gọi lại **đúng mô hình đó** | nghỉ mô hình (5xx: 5 phút, không trừ lượt; 429 phút: ít nhất 1 phút), chuyển ngay mô hình kế; tối đa đổi 4 lần mỗi đoạn |
| 3 | Chờ tới 90 s | 40 s (Gemma 90 s), quá thì nghỉ 10 phút và đổi |
| 4 | Không gửi `thinkingConfig` | Hydrogen `low`, 3.8 Flash `low`, còn lại (3 Flash, 3.6, Helium, các Lite, Gemma 4) `minimal`; 2.5 Flash Lite `thinkingBudget: 0`; bị 400 nhắc `thinking` / `schema` thì bỏ đúng phần đó, gửi lại một lần, nhớ cho lần sau |
| 5 | JSON bị cắt: bỏ cả đoạn, gọi lại (đã chạy thử) | `salvage`: giữ các cặp `{"i","t"}` còn nguyên, hỏi lại câu thiếu |
| 6 | `PLAN` cũ: 3.5 Lite → 3.1 Lite → 3.8 → 3.6 → 3 Flash → Hydrogen → 2.5 Lite, không có Helium, Gemma; `core()` trả rỗng với `gemma-…` (đã chạy thử) | thứ tự ở 47b; `core()` nhận Gemma |
| 7 | Chuỗi mô hình lưu trong `gemini.json` không có số phiên bản: thêm mô hình vào `PLAN` cũng không ai thấy | thêm `plan_v`, khác thì hỏi lại `GET v1beta/models` |
| 8 | `temperature` 0.3 | 0.15 |
| 9 | Lời dặn chỉ có "keep names as they are" | cách viết tên theo tiếng phim (47c); **bảng tên riêng của Sơn (mục 40) phải thắng luật này** |

Ý thêm của phiên này: `lastCall` đang chung cho mọi mô hình, nên đổi từ Hydrogen sang 3 Flash vẫn chờ 12 giây; nên nhớ giờ gọi theo từng mô hình. Tua phim giữa lúc đang đổi mô hình thì phải thôi ngay (kiểm `stop` ở đầu mỗi vòng).

Đã đúng sẵn: khớp mô hình theo tên từ danh sách Google; bỏ `part` có `thought: true`; 429 theo ngày / `limit: 0` thì bỏ tới hết ngày Los Angeles; 50 câu mỗi đoạn, 6 câu ngữ cảnh; `systemInstruction` + `responseSchema`; đoạn gấp 8 câu (mới bật, vừa tua) sẽ tự rơi vào nhóm "dưới 20 câu".

### 47b. Hạn mức gói miễn phí và thứ tự gọi (đo 24/12/2026, tính theo từng mô hình)
- 5 lượt/phút, 20 lượt/ngày: 4 Hydrogen, 3 Flash, Helium (`gemini-helium`), 3.8 Flash, 3.6 Flash. 15/phút, 500/ngày: 3.1 Flash Lite, 3.5 Flash Lite. 30/phút, 14.400/ngày, 16.000 token/phút: Gemma 4 31B, 26B.
- **Từ 20 câu:** 4 Hydrogen → 3 Flash → Helium → 3.8 Flash → 3.1 Lite → 3.5 Lite → Gemma 31B → Gemma 26B → 3.6 Flash.
- **Dưới 20 câu:** 3.1 Lite → 3.5 Lite → các bản 20 lượt → Gemma.
- Mức tin cậy: mới gọi thật một lần ở phiên readerPM, chất lượng do Claude chấm; mã Android chưa được Sơn xác nhận.

### 47c. Lời dặn viết tên (thay "keep names as they are")
- Trung (zh, yue), chỉ khi dịch sang tiếng Việt: `write Chinese names of people, places, sects, martial arts moves and treasures in their Sino-Vietnamese (Hán-Việt) reading with capitals, e.g. 李逍遥 -> Lý Tiêu Dao, 峨眉派 -> phái Nga Mi, never in Pinyin; translate idioms and lines of poetry by their meaning (a well-known Hán-Việt idiom may stay as it is)`
- Nhật: `write Japanese names in romaji (e.g. Tanaka Yuki), never translate their meaning, and leave out honorifics like -san or -chan unless they matter`
- Tiếng khác: giữ như cũ. Tiếng phim lấy từ `heardLang` hoặc `spoken` của các câu trong đoạn; dùng chung cho Groq.

### 47d. Groq (`subai/Groq.java`)
- Hạn mức từ 14/12/2026: 10 lượt/phút, 100 lượt/ngày, 8.000 token/phút mỗi mô hình. Mã đang giãn 2,5 s → phải ít nhất 6,3 s. Một lô 30 câu Nhật gửi đi khoảng 1.100 token (ước lượng), cộng phần trả về thì 10 lượt/phút vượt 8.000 token → phải giãn thêm theo số token.
- Ô "Mô hình" trong hộp Khoá Groq là ô gõ tự do: đổi thành hai lựa chọn `openai/gpt-oss-120b` (mặc định) và `qwen/qwen3.8-27b`; tên đã lưu mà không còn thì về mặc định. Hiện số lượt x/100.
- `Session.java`: câu "hết lượt Gemini hôm nay" viết cứng, hiện cả khi hết lượt Groq.
- Đã đúng sẵn: Groq là một lựa chọn trong Bộ dịch; chỉ tự chuyển khi hết lượt ngày hoặc khoá bị từ chối.

### 47e. Bộ nghe Cohere Transcribe 2.0 Nano (chưa có trong PlayerM)
- **Đã thử ở phiên này** bằng Java API + JNI sherpa-onnx **2.0.4** (đúng bản PlayerM dùng), Linux, 2 luồng, 8 đoạn 48,7 giây tiếng (Anh, Nhật, Hàn, Trung, Quảng Đông): đọc được bản bọc, 3 file đúng sha256. **Chưa thử trên Windows, tiếng Việt, tiếng phim thật.**

| Mô hình | giây nghe / giây tiếng | RAM đỉnh | Ghi chú |
|---|---|---|---|
| SenseVoice | 0,042 | 0,47 GB | sai vài chữ ("pieces of code", 開飯) |
| Cohere Nano | 0,078 | 1,5 GB | đúng cả 5 đoạn Anh, Nhật, Hàn, Trung gốc; Quảng Đông sai một chữ đầu; im lặng và tiếng ồn không bịa chữ |
| Qwen3-ASR | 0,302 | 1,9 GB | |

- File ở release `asr-models` của `PrimoGin/readerPM-Public-APK` (tải 578 MB, trên đĩa 955 MB); sha256 là của file **sau khi giải nén** (hợp với `Models.fetch`, `gzip: true`):
  - `cohere-nano-encoder.int8.onnx.gz` → 754.558.800 byte, `178e6ab1e93f4e3f19fcaef52d7051c18fa948ada3546018881d6beee968d04a`, tải 459.792.482
  - `cohere-nano-decoder.int8.onnx.gz` → 199.824.695 byte, `002d10a92376fc06bd10a83974fc464349eea85f693912be4432ba4f01f1ffd9`, tải 118.440.933
  - `cohere-nano-tokens.txt` → 207.432 byte, `21ab6cd6f8e45f78021764f2e904e66434ff3a82508463a7f0a218eada320899`
- 14 tiếng: vi en ja ko zh fr de es it pt nl pl el ar. Có dấu câu, Apache-2.0. Không cho giờ từng chữ, không báo tiếng đã nghe.
- Việc phải làm: gói mới trong `catalog.json` (cần `silero-vad`); `Asr.Sherpa` thêm engine cohere (`OfflineCohereTranscribeModelConfig`); mỗi câu `setOption("language", …)` và `setOption("use_itn", "1")` khi biết tiếng, `"0"` = tự nhận tiếng; câu chạm trần 6 mã/giây thì nghe lại với im lặng nối sau (dài bằng câu + 3 s), lấy bản dài hơn (đã thử: câu Nhật nhanh 1,7 lần từ bị cụt thành đủ); đoán tiếng theo chữ viết, 12 câu dài mà 3/4 giống nhau thì giữ; tên .srt `coherenano`; thêm vào bảng AI, menu, đo tốc độ. Mặc định nghe bằng CPU (chưa thử DirectML).
- Bản bọc làm riêng cho 2.0.4: nâng sherpa-onnx thì phải thử lại (`tools/wrap_cohere_nano.py` bên readerPM).

### 47f. Chờ Sơn chọn
1. Duyệt sửa bộ dịch (47a–47d).
2. Thêm Cohere Nano làm mô hình chọn tay; có cho "Tự chọn" dùng Nano với phim Hàn không.
3. Gộp với 4 mục đề nghị cho v32 (vạch chương + Bỏ qua, phụ đề có sẵn của YouTube, chốt chặn khi thoát, lặp A–B).

## 48. 24/12/2026 11:24 — Sơn: "Làm hết 3 việc trên rồi build đi" — build-32

Ba việc: sửa bộ dịch (47a–47d), thêm Cohere Nano (47e), và 4 mục đề nghị cho v32. Nano chỉ **chọn tay**, "Tự chọn" chưa dùng (kể cả phim Hàn), chờ Sơn nghe thử.

### 48a. Dịch
- `Gemini.java`: làm đủ 47a, 47b, 47c. `pick(n)` chọn mô hình theo số câu; `COOL` cho mô hình nghỉ; `LAST` nhớ giờ gọi theo từng mô hình; `call()` bỏ phần `thinking` / khuôn JSON khi bị 400; `salvage()` cứu JSON bị cắt; `parse()` trả `null` cho câu thiếu.
- Thêm ngoài bảng 47a: (1) còn dưới 4 câu mà mô hình không trả thì chỉ nghỉ 1 phút và trả `null`, không đổi hết các mô hình vì một câu khó; (2) Google chặn vì nội dung (`blockReason`, `finishReason` SAFETY…) thì chia đôi đoạn tới khi chỉ còn câu bị chặn, câu đó hiện tiếng gốc.
- `Session.java`: câu `null` được hỏi lại ở lô sau, 3 lần vẫn thiếu thì để tiếng gốc. Bộ nhớ phim có `trv: 2`; bộ nhớ của bản cũ có câu dịch rỗng thì dịch lại đúng các câu đó.
- `Groq.java`: 50 câu mỗi lượt, giãn ít nhất 6,3 s và theo số token Groq trả về (7.600/phút); hai mô hình (nút chọn trong hộp Khoá Groq); đếm x/100.
- `Langs.of` / `Langs.script`: tiếng của đoạn theo mô hình nghe, không có thì đoán theo chữ. `Names.RULE` ghi rõ bảng tên của Sơn thắng luật viết tên.
- **Thử:** `tools/mttest` (máy chủ giả, không cần khoá) 19/19. Chạy: `javac` các tệp `subai/*.java` + `tools/mttest/…/MtTest.java` với `-sourcepath <sherpa-onnx java-api>:src/main/java`, rồi `java app.playerm.subai.MtTest`. Thêm một lượt SubAI đầy đủ với Gemini giả: câu bị bỏ sót được hỏi lại, mở lại phim không gọi nữa, file .srt đủ. **Chưa gọi Google / Groq thật từ đây** (không có khoá).

### 48b. Cohere Nano
- Gói `cohere-nano` trong `catalog.json`; `Asr.Sherpa` engine `cohere`: `hearNano`, `nanoPass`, `voteNano`, `heldLang()`. Biết trước tiếng (lần nghe trước, nhãn bản tiếng) thì đặt luôn.
- **Thử ở đây (Linux):** tải qua SubAI đúng sha256; đoạn Nhật 1:50 phút nghe đủ 32 câu và giữ tiếng Nhật; đoạn trộn Anh, Hàn, Trung, Nhật ra đúng tiếng từng câu.

### 48c. Chương, Bỏ qua, lặp A–B
- `Chapters.kt`: chương lấy từ file (`VideoPlayer.chapterList`, vlcj `chapters().descriptions()`), không có thì từ trang web (yt-dlp `chapters`). Vạch trên thanh tua, tên chương trong bong bóng, menu Phát › Chương.
- Nút "Bỏ qua mở đầu / kết thúc" (phím **S**): theo **tên chương** (Opening, OP, Intro, Ending, ED, Credits, tiếng Việt, Nhật, Trung, Hàn), mở đầu dài tối đa 4 phút, kết thúc tối đa 12 phút. Hiện 12 giây đầu, sau đó hiện khi rê chuột. Đoạn kết là chương cuối thì nút thành "Tập kế tiếp". Phim không chia chương thì không có nút. Cách "VLC vẽ trực tiếp" không vẽ lên hình được nên nút nằm trong thanh điều khiển.
- Lặp A–B: phím PotPlayer **[** (đầu), **]** (cuối), **\** (thôi). Tua hẳn ra ngoài đoạn thì để yên, xem tới điểm cuối mới quay lại.
- Menu Phát dài quá cửa sổ nhỏ: tốc độ chuyển vào nhánh "Tốc độ".

### 48d. Phụ đề có sẵn của trang web
- `core/WebSubs.java`: đọc `subtitles`, `automatic_captions`, `chapters` trong `yt-dlp -J`. Kể ra: phụ đề người đăng làm, phụ đề máy nghe tiếng gốc (`xx-orig`), bản YouTube tự dịch sang tiếng Việt. YouTube thì lấy dạng `json3` rồi tự đổi thành .srt, vì .vtt máy nghe lặp câu. Tệp ở `<dữ liệu>\websubs`, xoá sau 14 ngày.
- Chỗ dùng: menu Phụ đề › Phụ đề của trang web (hiện như phụ đề thường); hộp "Dịch phụ đề có sẵn" (dòng "Trên trang web: …").

### 48e. Chốt chặn khi thoát
- `exitGuard()` trong `Main.kt`: quá 6 giây từ lúc bấm thoát mà app còn thì ghi các luồng vào `<dữ liệu>\exit-stuck.txt` rồi tự tắt hẳn. Thử bằng bản cố ý treo: tắt ở khoảng 6,5 giây; bản thường tắt trong 2 giây. Sơn thấy tệp này thì gửi, để biết kẹt ở đâu.
- **Sửa lại ở 48f:** chốt chặn này không cứu được khi cả máy ảo Java đứng.

### 48f. Dựng và thử build-32; tìm ra lỗi app không thoát hẳn (mục 44)
- build-32: run 51512596380, commit a22afe1. `test-gui` 18/18 (run 51513014749). `test-windows` **37/38** (run 51513012101): S bỏ qua, lặp A–B, sang tập kế, nút Bỏ qua ở cả hai cách vẽ, Cohere Nano nghe 35 câu trên Windows và dịch được. Nano nghe thiếu đầu câu đầu phim ("Good morning, every-").
- **Chưa thử được YouTube thật:** YouTube chặn máy của GitHub ("Sign in to confirm…"). Phần đọc và tải mới thử bằng trang giả.
- **Mục hỏng: đóng app lúc đang lặp A–B, tiến trình còn sống.** Lặp mở / đóng 40 lần (`tools/wintest/quit2.py`, workflow `test-quit.yml` kiểu `lap`, run lưu trong Actions): kẹt 12/40, trong đó 11/19 lần khi đang lặp A–B.
- **Nguyên nhân:** `quit()` giải phóng VLC xong thì vòng lặp A–B vẫn gọi `player.smoothTime()` → `mp.status().time()` trên vùng nhớ đã trả. Máy ảo Java đứng cả, nên chốt chặn 6 giây (một luồng Java) cũng không chạy. Vòng hiện phụ đề AI và lặp câu (R) cũng hỏi như vậy, nên nhiều khả năng đây là lỗi ở mục 44 (chưa chứng minh trực tiếp).
- **Sửa (commit dc9dc9c, CHƯA DỰNG):** `VideoPlayer` có cờ `dead`, mọi lệnh gọi VLC đi qua `vlc(...)`, giải phóng rồi thì trả giá trị rỗng. Thêm lệnh mới cho VLC thì **phải bọc `vlc(...)`**. Chốt chặn tắt bằng `TerminateProcess` (`ProcGuard.killSelf`) thay `halt`.
- **Thử lại:** thay mã hiện tại vào build-32 (`test-quit.yml`, `kieu=lap`, `va=1`: biên dịch nhánh main rồi thay jar, không ra bản mới): **0/40 kẹt**, lâu nhất 0,7 giây.
- Kèm theo trong commit đó: nút "Bỏ qua" ngắn lại khi thanh điều khiển chật ở cách "VLC vẽ trực tiếp" (trước đó đẩy mất nút toàn màn hình).
- Phiên này không được tạo release bằng tay (403), chỉ workflow tạo được.

## 49. 24/12/2026 12:46 — Sơn: ghi changelog trên GitHub, so với player khác, thêm hướng dẫn mô hình / card / đo — ĐÃ GHI, KHÔNG ĐỔI MÃ APP

- Viết `CHANGELOG.md`, `HUONG-DAN.md`, `README.md` (trước chỉ có chữ "nothing"). Tên nút trong hướng dẫn lấy từ mã. Ghi chú release từ bản sau có link tới hai file (sửa `build-windows.yml`); release cũ giữ nguyên vì phiên này không sửa release được.
- **So với mpv 0.42, PotPlayer, MPC-HC, VLC, chỉ phần phát phim. Thứ tự em đề nghị, Sơn chưa chốt:**
  1. **Nâng VLC đi kèm 3.0.21 → 3.0.24. ĐÃ LÀM, mục 50.** Bản 22/9/2026 vá hơn 130 lỗi bảo mật (betanews, Debian DSA-6515-1: tệp phim hỏng có thể chạy mã lạ). Đổi địa chỉ tải trong `build-windows.yml`, rồi thử lại: `avcodec-hw=d3d11va` với cách vẽ direct (mục 43), marquee UTF-8 (mục 42), danh sách plugin xoá bớt (mục 23), thoát app (mục 48f). Chưa làm.
  2. 4K và HDR ở cách "PlayerM vẽ hình": khung RV32 8-bit chép qua RAM. Hai hướng: cửa sổ trong suốt trên khung VLC (mục 41c), hoặc thử libmpv 0.42 (có D3D11 render API). Việc lớn, làm bản thử riêng.
  3. Bộ cài, gắn đuôi phim, báo có bản mới (bộ cài chỉ làm khi Sơn bảo).
  4. Còn thiếu: tìm phụ đề trên mạng, xoay / phóng hình, chỉnh màu, equalizer, bookmark và danh sách phát lưu lại, tự đổi phím.

## 50. 24/12/2026 12:59 — Sơn: "Ok dựng rồi build đi" — VLC 3.0.24, build-33

- **VLC 3.0.24:** bước lấy VLC tách ra `tools/vlc/prepare.ps1` (đổi bản ở dòng `$ver`, có so sha256 với tệp của VideoLAN), dùng chung cho `build-windows.yml` và bộ thử. Gói sau khi bỏ bớt: 83 MB; zip 159 MB.
- **Thử trước khi dựng** bằng đầu vào `va=1` của `test-windows` / `test-gui` / `test-quit`: `tools/wintest/thay-ma.sh` biên dịch nhánh main và lấy VLC hiện tại, thay vào build-32. Đạt 50/50, 18/18, 0/40 lần kẹt.
- **CPU:** hai lượt chạy trên hai máy GitHub khác nhau cho số chênh nhiều (4K 91 % và 132 % một nhân), không so được. So hai bản VLC trên **cùng một máy** (`test-hw.yml`, `va=1`): như nhau, H.264 4K 8–10 %, HEVC 10-bit 4K 22–29 % cả máy. Máy thử không có card nên **giải mã bằng card với VLC mới chưa thử được**, Sơn thử.
- **Lỗi thấy khi nâng:** VLC 3.0.24 tự nạp file `.ai.….vi.srt` PlayerM đã lưu cạnh phim, chữ chồng lên phụ đề AI. Sửa ở `AiSubs`: bật phụ đề AI ở mọi kiểu thì `ccOn = false` và tắt track phụ đề của VLC (dò lại mỗi giây, vì VLC chọn track muộn), tắt AI thì bật lại; Sơn tự bấm CC thì để nguyên cho phim đó (`ccKept`).
- **Bộ thử thêm:** 6 dạng phim (AV1, HEVC 10-bit + AC3 + ASS, MPEG-2, MPEG-4, VP9, WMV) ở cả hai cách vẽ, phụ đề trong phim; đầu vào `chi` để chạy riêng một bước.
- Chưa sửa, có từ trước: phim có phụ đề mà không đánh dấu mặc định thì VLC không tự bật, trong khi nút CC vẫn sáng.
- **Thử lại chính bản build-33 đã phát hành:** `test-windows` 50/50, `test-gui` 18/18, lặp đóng app 0/40 lần kẹt (run 51532888685, 51532892483, 51532895656).

## 51. 24/12/2026 15:14 — Sơn gửi file "Đối chiếu ba bản reader" (Android, iOS, PlayerM) — ĐÃ KIỂM PHẦN PLAYERM, CHƯA VIẾT MÃ, CHỜ SƠN DUYỆT

File xếp sáu lỗi cần bù; PlayerM dính **hai**, cả hai đã tái hiện trên mã hiện tại:
1. **HLS có "đầu giả" dài hơn 64 KB:** `Hls.tsStart` chỉ dò 64 KB đầu. Thử: phần giả 60 KB tìm ra, 70 KB và 200 KB trả 0 (không cắt) → VLC và SubAI không đọc được. Sửa: dò tới 4 MB, đòi nhiều byte đồng bộ liên tiếp hơn cho khỏi nhầm.
2. **SenseVoice nghe nhạc ra chữ:** 60 đoạn nhạc tổng hợp cho 28 lần "The.", 18 lần "I.", còn lại "Yeah.", "Okay.", "我."; 56/60 bị gắn tiếng Anh. `Session.voteLang` nhận mọi câu từ 2 ký tự, đủ 12 câu mà 3/4 cùng tiếng thì khoá tiếng → phim Nhật mở đầu bằng bài hát có thể bị giữ ở tiếng Anh và chuyển nhầm sang Parakeet. Chưa thử phim thật; trong app còn có VAD và DPDFNet lọc trước. Sửa: câu chỉ có một từ kiểu này không được bỏ phiếu; "The.", "I." đứng một mình thì không hiện. Cohere Nano không dính (bỏ phiếu theo chữ viết).

Bốn tính năng file đề nghị thêm vào PlayerM, đã kiểm là chưa có: mở link chia sẻ PikPak (lõi `PikPakApi.Share`, `shareList` có sẵn, thiếu giao diện), tìm phụ đề SubtitleCat, hẹn giờ tắt, dừng chờ phụ đề AI lúc mở phim (giờ chỉ có lúc tua, tắt sẵn). Bốn lỗi kia không phải của PlayerM: phần Gemini đã sửa ở mục 48, phần tải HLS thì PlayerM không có tính năng tải.

## 52. 24/12/2026 15:34 — Sơn: "Ok sửa 2 lỗi rồi viết 4 tính năng kia đi" — ĐÃ VIẾT, ĐÃ THỬ, CHƯA DỰNG (chờ "build")

### 52a. Hai lỗi
- `Hls.tsStart`: dò tới 4 MB, đòi 5 byte đồng bộ liên tiếp (gần cuối thì 3). Thử phần giả 0 / 1 / 60 / 70 / 200 / 3000 KB đều đúng, 0/40 tệp ngẫu nhiên bị nhận nhầm.
- `Session.musicNoise` bỏ "The.", "I.", "A." đứng một mình; `tellsMuch`: câu từ 2 chữ (hoặc 3 ký tự Á Đông) mới được bỏ phiếu tiếng phim. 60 đoạn nhạc tổng hợp: 0 câu được bỏ phiếu, còn 7 câu hiện ra ("Yeah."…). Chưa thử phim thật.

### 52b. Bốn tính năng
- **Dừng chờ lúc mở phim** (`AiSubs.waitAtOpen`): dùng chung công tắc "Dừng chờ phụ đề" với lúc tua (`aiWait`, tắt sẵn). Hai điều phải giữ: (1) đợi `onStarted()` do VLC báo cho **phim mới**, không nhìn `app.playing` vì lúc đó còn là của phim trước (bản đầu dừng nhầm phim cũ, phim mới vẫn chạy); (2) đợi giờ phát nhích hai lần mới dừng, không thì màn hình đứng ở hình phim cũ.
- **Link chia sẻ PikPak** (`PikPakSource.openShare`, `Actions.openShare / saveShared`): dán vào "Mở link…"; sai hoặc thiếu mật khẩu thì hiện hộp hỏi; link nhớ kèm mật khẩu trong danh sách link. Mục trong link có `nasId = "s:<mã chia sẻ>"`. PikPak cắt ngắn phim chưa lưu (readerPM ghi khoảng 10 phút): `onFinished` thấy phim ngắn hơn hẳn thời lượng thật thì không nhảy tập, mời bấm "Lưu và xem tiếp".
- **SubtitleCat** (`core/SubCat.java`, `ui/SubCatDialog.kt`): tự đọc HTML, không thêm thư viện. Tệp tải về nằm ở `<dữ liệu>/subs`, `Settings.subFile(key)` nhớ theo phim.
- **Hẹn giờ tắt** (`Actions.sleep`): số phút, 0 = thôi, -1 = hết phim này; "Đến giờ thì đóng PlayerM" nhớ trong `sleepQuit`.

### 52c. Lỗi thấy thêm khi thử: ô Tìm nhanh không nhận phím
Có từ trước. Ô chỉ xin con trỏ một lần sau 16 ms; máy vẽ chậm hơn thì lần xin mất luôn. Ô tìm thư viện và ô nhập trong hộp thoại viết cùng kiểu. Sửa: `grabFocus` (Theme.kt) xin lại tới khi vào được. **Ô chữ nào cần con trỏ sẵn thì dùng hàm này.**

### 52d. Kết quả thử
- Windows (mã mới ghép vào build-33): cả bộ 53/54 (run 51553087138), cái hỏng là "dừng chờ lúc mở phim"; sửa xong chạy riêng bước đó 5/5 (run 51559232347): đổi phim 5 lượt, mỗi lượt dừng đúng một lần khoảng 1 giây. Chưa chạy lại cả bộ sau lần sửa cuối. Rà giao diện 18/18 (run 51553135299). Ô Tìm nhanh 12/12.
- SubtitleCat **trang thật**: tìm, liệt kê tiếng, tải và nạp được.
- PikPak: chỉ thử với **máy chủ giả** (`tools/wine/gia/`): mật khẩu sai / đúng, thư mục, phim bị cắt, lưu rồi xem tiếp. **Chưa thử link thật**, máy thử không có tài khoản.
- Hẹn giờ: thử trong Wine với đồng hồ chạy nhanh: dừng phim, đóng app, hết phim này đều đúng.
- Bài thử mới trong `tools/wintest/test.py`: "ô tìm nhanh", "chờ lúc mở phim", "SubtitleCat". Nhật ký của lần chạy portable giờ lưu tên riêng, không ghi đè nhật ký chính.

## 53. 28/12/2026 — Xem WhisperJAV theo yêu cầu của Sơn: CHỈ NGHIÊN CỨU, chưa viết mã, chờ Sơn chọn

Nguồn: `meizhong986/WhisperJAV` (MIT, bản đọc là nhánh chính lúc 28/12, ghi chú phát hành 1.10.4). Công cụ Python tạo tệp .srt từ phim tiếng Nhật, chạy cả phim rồi mới có phụ đề.

- **Không ghép nguyên:** cần Python 3.13 + PyTorch, 8–15 GB đĩa; làm xong cả phim mới ra chữ, còn PlayerM nghe trước rồi hiện ngay.
- **Đáng lấy 1 – WhisperSeg** (`TransWithAI/Whisper-Vad-EncDec-ASMR-onnx`, MIT, 119 MB, ONNX): bộ dò tiếng nói học từ khoảng 500 giờ tiếng Nhật nói nhỏ, thì thầm. Họ đo trên **một** đoạn 283 giây: F1 0,787, Silero v6.2 0,654, Silero v3.1 0,625. PlayerM dùng Silero (ngưỡng 0,4) cho mọi mô hình; câu Silero bỏ sót thì mô hình nào cũng không nghe được. sherpa-onnx không chạy được mô hình này (vào [1,80,3000] log-mel, ra [1,1500] xác suất, mỗi khung 20 ms): phải gọi thẳng onnxruntime, tự tính log-mel. Thông số của họ: ngưỡng 0,35, đệm 300 ms.
- **Đáng lấy 2 – CrispASR** (`CrispStrobe/CrispASR`, C++, như llama-server cho mô hình nghe): có bản Windows Vulkan khoảng 25 MB và CUDA khoảng 684 MB, có máy chủ `/v1/audio/transcriptions` mà `OpenAi.transcribe` đang gọi. Mở được Haas-ja (0,9–1,6 GB bộ nhớ card), Cohere Transcribe 2 (2,9 GB), Qwen3-ASR 1.7B bản anime Nhật q8 (3,7 GB; số đo của họ trên RTX 3060). Có thể là lối thoát cho việc DirectML chậm hơn CPU (mục 27). Chưa chạy thử. Bản anime: dữ liệu học ghi GPL-3.0, giấy phép không rõ → chỉ để người dùng tự tải.
- **Đáng lấy 3 – dọn chữ lặp** (`repetition_cleaner.py`): "ああああ", "はい、はい、はい…" rút còn một hai lần. PlayerM chưa có gì ngoài `musicNoise`.
- **Không lấy:** danh sách 3590 câu "ảo giác" tiếng Nhật: viết cho Whisper (PlayerM không dùng) và xoá cả lời thật như "お母さん". Nghe hai lượt rồi gộp: tốn gấp đôi, không hợp xem trực tiếp.

## 54. 28/12/2026 06:20 — WhisperSeg, dọn chữ lặp, hướng dẫn CrispASR — ĐÃ VIẾT, CHƯA DỰNG

### 54a. Dọn chữ lặp (`Repeats.java`)
Gọi trong `Session.addLines`, cho mọi mô hình. Cụm 1–16 mẩu (một chữ Nhật/Trung/Hàn, hoặc một từ) lặp liền từ 4 lần thì để lại 2; số không đụng. Có tính dấu câu, nên "気持ちいい、いい、いい" giữ nguyên. 26/26 câu thử.

### 54b. WhisperSeg (`WhisperSeg.java`, `Ort.java`, gói `whisperseg` trong catalog)
- `Ort` gọi C API của chính `onnxruntime` đi kèm sherpa qua JNA, không thêm thư viện. Mở bằng **đường dẫn đủ**, vì Windows 11 có sẵn một `onnxruntime.dll` khác trong System32.
- Đầu ra của mô hình là **số thô (logit)**, không phải xác suất như trang giới thiệu ghi; phải qua sigmoid.
- Cửa sổ 30 giây gối nhau, cửa sổ đầu 10 giây để có câu sớm. `settled()` báo đã quyết tới đâu; `heardTo` tính theo số đó.
- Dùng khi phim tiếng Nhật (`heardLang`, hoặc phần lớn câu có kana với mô hình không nói tiếng), bật `softVoice` (cài `aiSoftVoice`, mặc định bật) và đã tải gói. Không mở được thì về Silero và báo.
- Gạt công tắc gửi `recut`: nghe lại từ chỗ đang xem. Mở lại phim cũ đã nghe bằng Silero thì **giữ nguyên**, khỏi tốn lượt dịch.
- Gói tải từ Hugging Face, ghim commit và sha256; cỡ tệp để -1 vì trang chỉ ghi "119 MB".

### 54c. Đã thử
- Phép tính log-mel khớp `WhisperFeatureExtractor` tới 1e-7. `Ort` chạy đúng trên Linux và trong Wine với cả hai bộ DLL (`sherpa`, `sherpa-dml`).
- Cả luồng SubAI trên Linux (`tools/nghe/`): Haas-ja thật, tiếng Nhật tổng hợp, **bộ dò giả** (đo độ to), 7 kiểu chạy: trúng 32/32 câu, giờ lệch nhiều nhất 0,55 giây. Máy chủ ngoài thử bằng máy chủ giả.
- Khung AI xem trong Wine.

### 54d. Thử bằng mô hình thật (nhánh `test`, Sơn đồng ý 28/12 07:09)
`.github/workflows/test-nghe.yml` + `tools/nghe/that.py`: chỉ chạy khi đẩy lên nhánh `test` commit **không** có [skip ci]; chỉ có quyền đọc, không ra bản, không ra release. Phim thử 393 giây, 112 câu tiếng Nhật (giọng edge-tts, thì thầm giả lập bằng LPC). Run cuối 52197597011:

| Kiểu câu | Silero: có chữ / giống lời | WhisperSeg: có chữ / giống lời |
|---|---|---|
| Bình thường | 16/16 · 99% | 16/16 · 100% |
| Nhỏ (-26 dB) | 11/16 · 58% | 16/16 · 100% |
| Thì thầm | 16/16 · 100% | 16/16 · 99% |
| Thì thầm nhỏ | 16/16 · 87% | 16/16 · 99% |
| Sát nhau 0,4 giây | 16/16 · 85% | 16/16 · 96% |
| Nhỏ, sát nhau 0,6 giây | 14/16 · 45% | 16/16 · 93% |
| Có nhạc nền | 16/16 · 85% | 16/16 · 100% |
| 60 giây không lời | 4 câu rác | 0 câu rác |

- Thời gian nghe cả phim: 16 → 23 giây (CPU máy GitHub); câu đầu 1,5 → 2,6 giây.
- **Đầu ra WhisperSeg không dùng thẳng được:** nó giữ điểm cao thêm khoảng 1 giây hai đầu câu, lúc đầu các câu dính thành dòng dài, hiện sớm 0,8 giây. Đã thêm: tách ở chỗ trũng (`DIP`, `RISE`, chỉ khi đó là chỗ lặng thật), tách ở khoảng lặng từ 0,34 giây trong đoạn, gọt hai đầu theo độ to, bỏ mẩu lặng giữa hai câu (nghe ra "うん。" bịa). Không đệm thêm `PAD` cho WhisperSeg, chữ sẽ bị nghe hai lần.
- **CrispASR 0.8.61 bản CPU:** nối được, Haas-ja q8 giống lời 94–100%. Phải thêm `-l ja`, không thì mỗi câu nó báo không đoán được tiếng.
- **Còn chưa thử:** phim thật (tiếng ồn, nhiều người nói), và CrispASR CUDA trên RTX 2060 (chờ Sơn).

### 54e. Khi Sơn nói "build"
Mã nằm ở nhánh `test`, **main chưa có**. Gộp `test` vào `main` trước, rồi mới chạy "Build Windows (PlayerM)" trên main.
