# Hướng dẫn PlayerM: mô hình, card đồ hoạ, đo tốc độ

Viết theo build-33. Bản này nói về phụ đề AI và card; danh sách phím nằm trong app (chuột phải › **Phím tắt**).

1. [Bật phụ đề AI lần đầu](#1-bật-phụ-đề-ai-lần-đầu)
2. [Chọn mô hình nghe](#2-chọn-mô-hình-nghe)
3. [Chọn bộ dịch](#3-chọn-bộ-dịch)
4. [Chọn card đồ hoạ](#4-chọn-card-đồ-hoạ)
5. [Đo tốc độ nghe](#5-đo-tốc-độ-nghe)
6. [Kiểm tra card có đang chạy](#6-kiểm-tra-card-có-đang-chạy)
7. [Phim 4K bị giật](#7-phim-4k-bị-giật)
8. [Gặp trục trặc](#8-gặp-trục-trặc)

## 1. Bật phụ đề AI lần đầu

1. Tải `PlayerM-portable.zip` ở [Releases](https://github.com/PrimoGin/PlayerM/releases), giải nén, chạy `PlayerM.exe`.
2. Mở một phim, bấm nút **AI** dưới hình.
3. Ở **Mô hình nghe**, để **Tự chọn** rồi bấm **Tải** (SenseVoice, 161 MB). Chấm hồng cạnh tên là chưa tải.
4. Ở **Bộ dịch**, chọn một trong ba:
   - **Gemini** hoặc **Groq**: bấm **Nhập khoá**, dán khoá, bấm **Kiểm tra** rồi **Lưu**.
   - **Hy-MT3**: không cần khoá, không cần mạng, tải khoảng 1,4 GB.
5. Gạt công tắc ở góc trên của khung, hoặc bấm `Alt+I`.

Khoá chỉ nhập trong app và được mã hoá trên máy. Đừng gửi khoá cho ai, đừng dán vào GitHub.

## 2. Chọn mô hình nghe

| Phim nói tiếng | Nên dùng | Tải | Ghi chú |
|---|---|---|---|
| Chưa biết, hoặc nhiều tiếng | **Tự chọn** | 161 MB | SenseVoice nhận tiếng rồi tự chuyển sang mô hình hợp hơn, nếu mô hình đó đã tải |
| Anh, châu Âu | **Parakeet** | 483 MB | Chính xác hơn SenseVoice; "Tự chọn" tự dùng |
| Nhật | **Haas-ja** | 659 MB | Chính xác hơn SenseVoice; "Tự chọn" tự dùng |
| Trung, Hàn, Quảng Đông | **SenseVoice** | 161 MB | Nhanh và nhẹ nhất trong ba mô hình đã đo cùng nhau |
| Việt | **Zipformer tiếng Việt** | 77 MB | Chỉ nghe tiếng Việt |
| Muốn một mô hình cho nhiều tiếng | **Cohere Nano** | 578 MB | 14 tiếng, tốn khoảng 1,5 GB RAM. Mới thêm, có thể hụt chữ ở vài câu |
| Nhiều nhạc nền, tiếng ít gặp | **Qwen3-ASR** | 987 MB | 30 tiếng, nặng và chậm nhất |

- **Moonshine** (Nhật, Hàn, Trung, Việt) chỉ dùng khi xem PikPak hay link web. Tải trong hộp Mô hình, "Tự chọn" sẽ tự dùng.
- **Lọc nhạc nền (DPDFNet)**, 10 MB: bật khi nhạc to làm nghe sai. Thấy mất chữ thì tắt đi.
- **Bắt giọng nhỏ (WhisperSeg)**, 119 MB (từ build-34): chỉ có tác dụng với phim tiếng Nhật. Bấm **Tải** một lần, app tự dùng. Gạt công tắc thì app nghe lại từ chỗ đang xem, nên so hai cách ngay trên một phim được.
- Tải, xoá, đổi thư mục mô hình: khung AI › **Mô hình và máy chủ AI…**

### Nghe bằng card NVIDIA qua CrispASR (thử)

Nghe bằng card trong PlayerM (DirectML) thường chậm hơn CPU. [CrispASR](https://github.com/CrispStrobe/CrispASR) là chương trình riêng, miễn phí, chạy mô hình nghe bằng CUDA. PlayerM nối vào nó như một máy chủ AI trên máy (dùng được từ build-33).

> Đã chạy thử CrispASR 0.8.61 bản CPU trên Windows, nối với PlayerM được. Bản CUDA với card thật thì chưa thử.

1. Vào [trang tải của CrispASR](https://github.com/CrispStrobe/CrispASR/releases/latest), tải `crispasr-windows-x86_64-cuda.zip` (khoảng 840 MB, đã kèm CUDA). Giải nén **tất cả** ra một thư mục, ví dụ `D:\CrispASR`. Chỉ tải từ trang này.
2. Tải một mô hình, để cùng thư mục với `crispasr.exe`:

   | Mô hình | Tệp | Cỡ | Bộ nhớ card |
   |---|---|---|---|
   | [Haas-ja](https://huggingface.co/cstr/Haas-ja-v1.0-GGUF) (nên thử trước, so được với Haas-ja trong app) | `haas-ja-v1.0-q8_0.gguf` | 656 MB | khoảng 1 GB |
   | [Qwen3-ASR 1.7B anime Nhật](https://huggingface.co/cstr/qwen3-asr-1.7b-ja-anime-GGUF) | `qwen3-asr-1.7b-ja-anime-q8_0.gguf` | 2,5 GB | khoảng 3,7 GB |

3. Mở thư mục đó, bấm vào thanh địa chỉ, gõ `cmd` rồi Enter. Dán lệnh sau, đổi tên tệp nếu dùng mô hình khác:

   ```
   crispasr.exe --server -m haas-ja-v1.0-q8_0.gguf --port 8090 -l ja
   ```

   `-l ja` là phim tiếng Nhật. Để yên cửa sổ đen này trong lúc xem phim. Tắt nó là tắt máy chủ.
4. Mở trình duyệt vào `http://127.0.0.1:8090/v1/models`. Hiện ra chữ có tên mô hình là chạy được.
5. Trong PlayerM: khung AI › **Mô hình và máy chủ AI…** › **Thêm máy chủ…**
   - Tên: `CrispASR Haas`
   - Dùng để: **Nghe tiếng phim**
   - Địa chỉ: `http://127.0.0.1:8090`
   - Bấm **Thử kết nối**, bấm chọn mô hình hiện ra, rồi **Lưu**
6. Ở khung AI, mục **Mô hình nghe**, chọn **CrispASR Haas** rồi bật phụ đề AI.

**So với cách cũ:** mở cùng một phim, bật mỗi cách một phút, xem khung AI ghi "đã nghe" tới đâu. Mở Task Manager › Performance xem card NVIDIA có chạy không.

**Không chạy:** Windows hỏi về tường lửa thì chọn từ chối cũng được, vì chỉ dùng trong máy. Báo thiếu bộ nhớ card thì tắt Hy-MT3 hoặc dùng Haas-ja. Cổng 8090 bận thì đổi số, ở cả lệnh lẫn PlayerM.

## 3. Chọn bộ dịch

| Bộ dịch | Cần gì | Hợp khi |
|---|---|---|
| **Gemini** | Mạng, khoá Google AI Studio | Dùng hằng ngày. Tự đổi mô hình khi hết lượt hay quá tải |
| **Groq** | Mạng, khoá Groq | Thay khi Gemini hết lượt. Khoá miễn phí 100 lượt mỗi ngày, mỗi lượt tới 50 câu |
| **Hy-MT3** | Tải khoảng 1,4 GB, nên có card | Không có mạng, hoặc không muốn gửi lời thoại ra ngoài |
| **Máy chủ AI trên máy** | Ollama, LM Studio, llama-server… | Đã có sẵn mô hình riêng |

- Gemini hoặc Groq hết lượt trong ngày thì app tự chuyển sang bộ kia (nếu có khoá), rồi tới Hy-MT3 (nếu đã tải).
- Tên nhân vật dịch mỗi lúc một kiểu: khung AI › **Tên riêng…**, ghi tên gốc và cách viết. Các câu có tên đó được dịch lại.
- Phim đã có phụ đề chữ: chọn **Dịch phụ đề có sẵn…**, nhanh và đúng hơn nghe tiếng.
- Phim chưa có phụ đề (từ build-34): bấm **Tìm trên mạng…** trong khung AI. Bản tiếng Việt thì bấm **Dùng**, bản tiếng khác thì bấm **Dịch sang tiếng Việt**. Nhiều bản trên SubtitleCat do máy dịch, chữ lệch tiếng thì thử bản khác.

## 4. Chọn card đồ hoạ

Có ba việc dùng card, chỉnh ở ba chỗ khác nhau:

| Việc | Chỉnh ở đâu | Nên để |
|---|---|---|
| Giải mã phim | Cài đặt (`F5`) › **Giải mã phim bằng card đồ hoạ** | Bật |
| Dịch bằng Hy-MT3 | Khung AI, chọn Hy-MT3 › **Card chạy Hy-MT3** | Tự động (chọn card rời mạnh nhất) |
| Nghe tiếng | Khung AI › **Nghe tiếng bằng card (thử)** | Tắt, trừ khi đo thấy card nhanh hơn |

**Card NVIDIA:** tải thêm gói **Tăng tốc NVIDIA (CUDA) cho Hy-MT3** (767 MB). Không có gói này, Hy-MT3 chạy bằng Vulkan. Lần đầu mở bằng CUDA có thể mất vài phút, các lần sau nhanh hơn.

**Vì sao nghe tiếng nên để CPU:** trên máy đã thử (RTX 2060), CPU nhanh hơn card ở cả ba mô hình chạy được trên card: Parakeet, Haas-ja và Qwen3-ASR. SenseVoice, Zipformer và Moonshine bị lỗi trên card, app tự chuyển về CPU. Máy khác có thể khác, nên hãy đo.

## 5. Đo tốc độ nghe

1. Tải sẵn các mô hình muốn so.
2. Mở phim, tua tới đoạn **có nhiều lời thoại**, tắt phụ đề AI.
3. Muốn đo cả card: **Card đồ hoạ** không được để "Chỉ CPU".
4. Khung AI › **Đo tốc độ nghe…** › **Bắt đầu đo**.

App lấy 30 giây tiếng từ chỗ đang xem, cho từng mô hình nghe cùng đoạn đó bằng card rồi bằng CPU.

**Đọc kết quả**

| Dòng hiện ra | Nghĩa là |
|---|---|
| `nhanh gấp 10 lần` | 10 giây tiếng nghe trong 1 giây. Số càng lớn càng tốt |
| `nhanh gấp 1 lần` trở xuống | Không kịp phim, nên đổi mô hình nhẹ hơn |
| `mở … giây` | Thời gian nạp mô hình, chỉ mất một lần lúc đầu |
| `lần đầu … giây` | Thời gian nghe câu đầu tiên, thường chậm hơn các câu sau, nhất là trên card |
| `Nghe được: …` | Chữ nghe ra, dùng để so **độ đúng**, không chỉ tốc độ |
| `không chạy được trên card, đã về CPU` | Card không chạy được mô hình này, cứ dùng CPU |
| `Nên dùng card / CPU cho mô hình này` | Kết luận của app |

Từ khoảng gấp 5 lần trở lên thì chọn mô hình nghe **đúng** hơn, không cần chọn cái nhanh nhất. Đo hai đoạn khác nhau cho chắc.

## 6. Kiểm tra card có đang chạy

**Trong app:** khung AI ghi "Hy-MT3 đang chạy bằng …" và "Đang nghe bằng card (DirectML)" hoặc "bằng CPU".

**Trong Windows:** mở Task Manager (`Ctrl+Shift+Esc`) › Performance › chọn card, xem lúc phim đang chạy:

| Đồ thị | Có số là |
|---|---|
| **Video Decode** | Card đang giải mã phim |
| **3D** | Card đang vẽ hình lên màn hình |
| **CUDA** (chọn trong danh sách của đồ thị) hoặc bộ nhớ card tăng | Hy-MT3 đang chạy trên card |

Máy có hai card thì xem cả hai: phim có thể được giải mã bằng card tích hợp, còn Hy-MT3 chạy trên card rời.

## 7. Phim 4K bị giật

Làm từng bước, mỗi bước xem lại CPU trong Task Manager:

1. Tắt phụ đề AI. Hết giật thì do máy đang nghe hoặc dịch nặng: chọn mô hình nhẹ hơn, hoặc dịch bằng Gemini.
2. Cài đặt (`F5`): bật **Giải mã phim bằng card đồ hoạ**, rồi mở lại phim.
3. Vẫn giật: Cài đặt › **VLC vẽ trực tiếp**, bấm **Lưu**, đóng mở lại app. Cách này nhẹ nhất, nhưng nút và thông báo không hiện đè lên hình.
4. Hình sai màu hoặc đứng: tắt **Giải mã phim bằng card đồ hoạ**.

## 8. Gặp trục trặc

| Hiện tượng | Thử |
|---|---|
| Có chữ gốc nhưng không có bản dịch | Xem dòng trạng thái đầu khung AI: thường là thiếu khoá hoặc hết lượt trong ngày |
| Bật phụ đề AI thì phụ đề thường biến mất | App tự tắt để chữ không chồng nhau (từ build-33). Bấm **CC** để xem cả hai |
| Mở phim hay tua xong, vài giây đầu chưa có chữ | Bật **Dừng chờ phụ đề** trong khung AI: phim dừng tới khi có câu đầu rồi tự chạy (lúc mở phim: từ build-34) |
| Nghe sai tiếng | Chọn thẳng mô hình của tiếng đó thay vì "Tự chọn" |
| Hy-MT3 báo "đang mở" rất lâu | Lần đầu dùng CUDA phải chờ vài phút |
| App không tắt được khi đang lặp A–B (build-32) | Bấm `\` trước khi đóng; đã kẹt thì tắt bằng Task Manager |
| Chuyển sang máy khác | Nhập lại khoá Gemini, Groq, tài khoản PikPak và mật khẩu NAS, vì chúng mã hoá theo tài khoản Windows |

**File nhật ký** nằm trong thư mục dữ liệu (Cài đặt › Thư mục dữ liệu ghi đường dẫn): `subai.log` (nghe, dịch), `llama-server.log` (Hy-MT3), `exit-stuck.txt` (lúc thoát bị kẹt). Nhật ký có thể chứa tên phim và địa chỉ NAS: xem lại trước khi đăng lên GitHub.
