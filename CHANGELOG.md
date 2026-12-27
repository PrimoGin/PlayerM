# Lịch sử thay đổi PlayerM

Giờ Việt Nam. Bản tải ở [Releases](https://github.com/PrimoGin/PlayerM/releases), chỉ giữ 3 bản mới nhất. Cách dùng: [HUONG-DAN.md](HUONG-DAN.md).

- [Chưa dựng](#chưa-dựng)
- [Các bản đã dựng](#build-33--24122026)
- [Cần cải thiện so với player khác](#cần-cải-thiện-so-với-player-khác)

## Chưa dựng

Đã viết và thử, sẽ có ở bản kế tiếp.

**Mới**
- Mở link chia sẻ PikPak: dán link vào "Mở link…" (`Ctrl+U`), có hỏi mật khẩu nếu link cần. Phim chưa lưu thì PikPak có thể chỉ cho xem một đoạn; bấm "Lưu và xem tiếp" để lưu vào PikPak của mình.
- Tìm phụ đề trên mạng (SubtitleCat): menu Phụ đề › "Tìm phụ đề trên mạng…". Dùng ngay hoặc đem dịch sang tiếng Việt; lần sau mở phim tự nạp lại.
- Hẹn giờ tắt: menu Phát › "Hẹn giờ tắt", từ 15 đến 120 phút hoặc hết phim này. Đến giờ thì dừng phim, hoặc đóng luôn PlayerM.
- "Bắt giọng nhỏ (WhisperSeg)" trong khung AI, tải 119 MB: phim tiếng Nhật được cắt câu bằng bộ dò học từ giọng nói nhỏ, thì thầm, để bớt sót câu.
- Chữ lặp do nghe nhầm nhạc, tiếng thở ("ああああああ", "no no no no no") được rút còn hai lần.
- "Dừng chờ phụ đề" trong khung AI: vừa mở phim hay vừa tua thì dừng tới khi có câu đầu rồi tự chạy. Tắt sẵn.

**Sửa lỗi**
- SenseVoice nghe nhạc ra "The.", "I." và có thể tưởng nhầm phim nói tiếng Anh.
- Một số link web phát bị lỗi vì phần ảnh giả ở đầu đoạn phim dài hơn 64 KB.
- Ô Tìm nhanh (`Ctrl+K`) thỉnh thoảng mở ra mà gõ không vào chữ.

## build-33 – 24/12/2026

**Tốt hơn**
- Nâng lõi VLC từ 3.0.21 lên 3.0.24: vá hơn 130 lỗi bảo mật, kèm bộ giải mã mới (FFmpeg 8.1.2).

**Đổi cách làm**
- Bật phụ đề AI thì phụ đề thường tự tắt để hai lớp chữ không chồng nhau; tắt phụ đề AI thì bật lại. Muốn xem cả hai thì bấm **CC**.

**Sửa lỗi**
- Đóng app lúc đang lặp A–B có thể làm cửa sổ đứng, tiến trình còn sống. Thử đóng 40 lần trên Windows: trước khi sửa kẹt 12 lần, sau khi sửa không kẹt lần nào.
- Ở cách "VLC vẽ trực tiếp", cửa sổ chật thì nút "Bỏ qua" đẩy mất nút toàn màn hình.

## build-32 – 24/12/2026

**Mới**
- Vạch chương trên thanh tua, tên chương khi rê chuột, menu Phát › Chương.
- Nút "Bỏ qua mở đầu / kết thúc" (phím `S`), khi phim có chia chương và tên chương cho biết đó là đoạn mở đầu hay kết thúc.
- Lặp đoạn A–B: `[` đặt đầu, `]` đặt cuối, `\` thôi lặp.
- Lấy phụ đề có sẵn của trang web (YouTube…): hiện như phụ đề thường, hoặc đem dịch.
- Mô hình nghe Cohere Nano: 14 thứ tiếng, chọn tay.

**Tốt hơn**
- Gemini: thêm mô hình miễn phí, tự đổi khi quá tải hoặc trả thiếu câu, hỏi lại câu bị bỏ sót. Tên riêng phim Trung viết theo Hán-Việt, phim Nhật viết romaji.
- Groq: chạy theo hạn mức mới (100 lượt mỗi ngày), chọn một trong hai mô hình.
- Thoát quá 6 giây chưa xong thì app tự tắt.

**Lỗi đã biết, đã sửa ở build-33:** đóng app lúc đang lặp A–B có thể bị kẹt. Bấm `\` để thôi lặp trước khi đóng.

## build-31 – 23/12/2026

**Sửa lỗi**
- Hộp thoại không còn chìm ra sau cửa sổ chính; khung Phụ đề AI không còn giữ chuột khi chuyển qua chương trình khác.
- Menu chuột phải và ô Tìm nhanh tự đóng khi sang cửa sổ khác.
- Cửa sổ nhỏ không còn bị cắt nút; mọi hộp thoại có thanh cuộn.

## build-30 – 22/12/2026

**Mới**
- Giải mã phim bằng card đồ hoạ ở cách "PlayerM vẽ hình" (bật sẵn trong Cài đặt).
- Theo câu phụ đề AI: `Home` về đầu câu, `End` tới câu kế, `R` lặp câu.
- Bảng tên riêng khi dịch, dùng chung cho cả thư mục phim.
- Lăn chuột trên thanh tua để tua; giữ màn hình sáng khi đang phát.

**Sửa lỗi**
- Đổi phim lúc Hy-MT3 đang mở bằng CUDA không còn bị tụt về Vulkan.
- "VLC vẽ trực tiếp": phụ đề AI hiện đúng cỡ và đúng chữ tiếng Việt, tiếng Nhật.
- Phím Space dùng được ngay sau khi mở phim từ Windows.

## build-29 – 22/12/2026

- Phim 4K được thu nhỏ trước khi vẽ, đỡ tốn CPU và RAM.
- Ảnh xem trước trên thanh tua, danh sách câu phụ đề AI (`Alt+E`), hộp Kiểu chữ.
- Toàn màn hình không còn bị thu nhỏ khi cửa sổ khác lên trước.

## build-27 – 22/12/2026

- Bản dịch hiện từng câu, tua thì bỏ đoạn đang dịch dở, chữ khớp giờ hơn, nhường CPU cho phim.
- Sửa 14 lỗi rà được trong build-26: kéo thả, phím khi đang gõ, hộp thoại bị che, nhớ chỗ xem dở…

## build-23 đến build-26 – 21 và 22/12/2026

- Dữ liệu portable: cất cài đặt cạnh PlayerM.exe.
- Đổi được thư mục mô hình; Hy-MT3 mở nhanh hơn từ lần thứ hai trên card NVIDIA.
- Đo tốc độ nghe chạy riêng: mô hình làm văng card thì PlayerM vẫn chạy, lần sau tự nghe bằng CPU.
- Đóng app thì tắt hết tiến trình phụ đề AI.
- Kéo thả phim, "Mở bằng PlayerM", phím cho thư viện, hộp chọn file riêng.

## build-20 đến build-22 – 20 và 21/12/2026

- Mở link web: video trực tiếp, HLS, YouTube và trang khác qua yt-dlp.
- Thêm Haas-ja, Qwen3-ASR, Moonshine, lọc nhạc nền DPDFNet, dịch bằng Groq.
- Chọn card đồ hoạ, nghe tiếng bằng card (thử), đo tốc độ nghe.
- Ảnh nhỏ và thời lượng trong thư viện; phím tắt theo PotPlayer.
- Bản tải nhẹ hơn: từ khoảng 400 MB còn 156 MB.

## build-5 đến build-18 – 19/12/2026

- Những bản đầu tiên: phát phim trên máy, NAS (SMB, WebDAV, FTP) và PikPak; giao diện, menu chuột phải, danh sách tách riêng.
- Phụ đề AI: nghe tiếng phim, dịch bằng Gemini hoặc Hy-MT3 trên máy.

---

## Cần cải thiện so với player khác

So ngày 24/12/2026, chỉ xét phần **phát phim**, với mpv 0.42, PotPlayer, MPC-HC và VLC. Các mục dưới là đề nghị, chưa mục nào được chốt làm.

### Nên làm trước

| Việc | PlayerM bây giờ | Player khác |
|---|---|---|
| **Phim 4K nhẹ hơn** | Cách "PlayerM vẽ hình": card đã giải mã được (từ build-30) nhưng mỗi khung hình vẫn phải chép về RAM rồi mới vẽ, chưa đo lại trên máy thật. Cách "VLC vẽ trực tiếp" nhẹ hơn nhiều: cùng một phim 4K, CPU cả máy từ 97% còn 26% (đo một lần) | [MPC-HC](https://www.techspot.com/downloads/4411-media-player-classic-home-cinema.html) và PotPlayer giải mã, vẽ thẳng trên card |
| **HDR** | "PlayerM vẽ hình" nhận khung hình 8-bit nên không xuất được HDR; chưa kiểm phim HDR lên màu ra sao ở cả hai cách vẽ | mpv, PotPlayer, [MPC-HC](https://github.com/clsid2/mpc-hc) phát được HDR; PotPlayer còn cho [chọn kiểu đổi HDR sang SDR](https://www.videohelp.com/software/PotPlayer/version-history) |
| **Cài đặt và cập nhật** | Chỉ có file zip; tự tay gắn đuôi phim với PlayerM, tự tải bản mới | MPC-HC, PotPlayer, VLC có bộ cài |

### Tính năng còn thiếu

| Việc | Player đã có |
|---|---|
| Xoay, lật, phóng to hình | MPC-HC, PotPlayer, VLC, mpv |
| Chỉnh sáng, tương phản, màu | PotPlayer, VLC, mpv |
| Chỉnh âm sắc (equalizer) | PotPlayer, VLC |
| Đánh dấu chỗ trong phim (bookmark), lưu danh sách phát | PotPlayer |
| Tự đổi phím tắt trong app | MPC-HC, PotPlayer, VLC, mpv |
| Làm nét hình bằng card NVIDIA RTX | PotPlayer |
| Menu đĩa Blu-ray, Dolby Vision hai lớp | [mpv 0.42](https://www.fosslinux.com/163570/mpv-0-42-released-dvd-menus-hdr-wayland.htm) |

### Chỗ PlayerM đang có lợi

- **Phụ đề AI:** nhiều mô hình nghe, dịch sang tiếng Việt cả qua mạng lẫn trên máy, có bảng tên riêng. PotPlayer tạo phụ đề bằng Whisper; [VLC bản chính thức chưa có](https://www.ghacks.net/2025/01/13/vlc-to-add-support-for-offline-ai-subtitles-and-translations/).
- PikPak, NAS và link web nằm chung một thư viện.

### Hướng dài hơi

4K và HDR vướng cùng một chỗ: cách lấy hình từ VLC 3. Hai đường đi:
1. Để VLC tự vẽ, còn giao diện và phụ đề nằm ở một cửa sổ trong suốt phía trên.
2. Thử lõi mpv: bản 0.42 cho app khác [vẽ hình bằng Direct3D 11](https://ubuntuhandbook.org/index.php/2026/11/mpv-0-42-0-released-right-click-menu-wayland/).

Cả hai đều là việc lớn, cần làm bản thử riêng trước khi quyết.
