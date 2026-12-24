# Lấy VLC, bỏ phần PlayerM không dùng, để ở build/vlc-staging/vlc. Dùng chung cho build-windows.yml và các bộ thử.
# Chạy từ thư mục gốc của repo.
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
New-Item -ItemType Directory -Force build/vlc-staging | Out-Null
$ver = "3.0.24"
$url = "https://download.videolan.org/pub/videolan/vlc/$ver/win64/vlc-$ver-win64.zip"
Invoke-WebRequest -Uri $url -OutFile vlc.zip
$want = ((Invoke-WebRequest -Uri "$url.sha256").Content | ForEach-Object { if ($_ -is [byte[]]) { [Text.Encoding]::ASCII.GetString($_) } else { "$_" } }).Trim().Split(" ")[0]
$got = (Get-FileHash vlc.zip -Algorithm SHA256).Hash
Write-Host "VLC $ver sha256 $got"
if ($got -ne $want) { throw "vlc.zip sai sha256 (cần $want)" }
Expand-Archive vlc.zip -DestinationPath vlc-tmp -Force
$dir = Get-ChildItem vlc-tmp -Directory | Select-Object -First 1
Move-Item $dir.FullName build/vlc-staging/vlc
Test-Path build/vlc-staging/vlc/libvlc.dll
# Làm nhẹ (HANDOFF mục 22, cách 3): PlayerM chỉ dùng libvlc để phát. Bỏ bản dịch giao diện VLC, giao diện
# Qt/skins, phát sóng/ghi luồng, hiệu ứng nhạc, dò mạng, bộ mã hoá x264/x265, vài nguồn hiếm (SRT, VNC, DCP,
# DirectShow, thẻ TV), nhạc game; giữ mọi bộ giải mã, đọc định dạng, đường vào, xuất hình/tiếng, phụ đề.
$v = "build/vlc-staging/vlc"
$before = (Get-ChildItem $v -Recurse -File | Measure-Object Length -Sum).Sum
foreach ($d in "locale","skins","lua/http","plugins/gui","plugins/access_output","plugins/stream_out","plugins/mux","plugins/visualization","plugins/services_discovery") {
  if (Test-Path "$v/$d") { Remove-Item -Recurse -Force "$v/$d" }
}
foreach ($f in "plugins/codec/libx265_plugin.dll","plugins/codec/libx264_plugin.dll","plugins/codec/libx26410b_plugin.dll","plugins/codec/libschroedinger_plugin.dll","plugins/access/libaccess_srt_plugin.dll","plugins/access/libvnc_plugin.dll","plugins/access/libdcp_plugin.dll","plugins/access/libdshow_plugin.dll","plugins/access/libdtv_plugin.dll","plugins/demux/libsid_plugin.dll","plugins/demux/libgme_plugin.dll","plugins/demux/libmod_plugin.dll","axvlc.dll","npvlc.dll") {
  if (Test-Path "$v/$f") { Remove-Item -Force "$v/$f" }
}
# Dựng lại danh mục plugin (plugins.dat) cho đúng các plugin còn lại; không được thì xoá để libvlc tự dò.
& "$v/vlc-cache-gen.exe" "$v/plugins"
if ($LASTEXITCODE -ne 0) { Write-Host "vlc-cache-gen lỗi $($LASTEXITCODE), xoá plugins.dat"; Remove-Item -Force "$v/plugins/plugins.dat" -ErrorAction SilentlyContinue }
Remove-Item -Force "$v/vlc-cache-gen.exe","$v/vlc.exe" -ErrorAction SilentlyContinue
$after = (Get-ChildItem $v -Recurse -File | Measure-Object Length -Sum).Sum
Write-Host ("VLC: {0:N1} MB -> {1:N1} MB" -f ($before/1MB), ($after/1MB))
foreach ($f in "libvlc.dll","libvlccore.dll","plugins/codec/libavcodec_plugin.dll","plugins/demux/libmkv_plugin.dll","plugins/video_output/libdirect3d11_plugin.dll","plugins/audio_output/libmmdevice_plugin.dll") {
  if (-not (Test-Path "$v/$f")) { throw "VLC thiếu $f" }
}
