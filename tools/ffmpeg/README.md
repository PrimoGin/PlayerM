# ffmpeg rút gọn cho PlayerM

`build.sh` dựng ffmpeg 9.1 cho Windows x64 chỉ gồm các thành phần trong `components.txt` (đọc tiếng cho phụ đề AI,
ảnh nhỏ thư viện, đọc thời lượng/bản tiếng, xuất phụ đề có sẵn ra SRT), thay cho bản BtbN đầy đủ (ffmpeg.exe 139 MB).

Công thức phỏng theo `tools/ffmpeg` của Mister Download Manager (https://github.com/anefzaoui/misterdownloadmanager,
GPL 3; readerPM chép nguyên ở nhánh `ffmpeg-build`, MDM commit f8f341e45b93af20a95890f63752522cb464bbc3 Tue Dec 15 16:57:59 2026 +0100): cùng bản ffmpeg, llvm-mingw, zlib,
dav1d và mã kiểm SHA-256; PlayerM bỏ LAME, Opus, libvpx, OpenH264, OpenSSL vì không mã hoá gì. Danh sách thành phần là
của PlayerM, mỗi dòng ghi việc cần nó.

Workflow `.github/workflows/build-ffmpeg.yml` (chạy tay) dựng và đăng vào release `ffmpeg-win` (`ffmpeg-win.zip`).
Workflow dựng PlayerM tải file đó; chưa có release thì dùng ffmpeg BtbN.

Bản ra là LGPL 2.1 trở lên (không bật phần GPL), TLS bằng Schannel của Windows. Giấy phép từng phần nằm trong
`bin/LICENSE-*.txt` của file zip.

Thêm thành phần: thêm dòng vào `components.txt`, chạy lại workflow; `build.sh` báo lỗi nếu configure không bật được dòng nào.
