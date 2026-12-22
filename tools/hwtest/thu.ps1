# Thử ép VLC 3 giải mã bằng card khi trả khung hình cho PlayerM (HANDOFF mục 43). Chỉ đọc libvlc của PlayerM, không sửa gì.
param([string]$Vlc = "", [int]$Giay = 10)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $Vlc) {
  foreach ($d in "$env:USERPROFILE\Desktop\PlayerM", "$env:USERPROFILE\OneDrive\Desktop\PlayerM") {
    $p = "$d\app\resources\vlc"; if (Test-Path "$p\libvlc.dll") { $Vlc = $p; break }
  }
}
while (-not (Test-Path "$Vlc\libvlc.dll")) { $x = Read-Host "Dán đường dẫn thư mục PlayerM (có PlayerM.exe)"; $Vlc = "$($x.Trim('"'))\app\resources\vlc" }
$env:VLC_PLUGIN_PATH = "$Vlc\plugins"
$env:PATH = "$Vlc;$env:PATH"
Add-Type -TypeDefinition @'
using System; using System.Runtime.InteropServices; using System.Threading;
public static class V {
  [DllImport("kernel32", CharSet=CharSet.Unicode)] public static extern bool SetDllDirectory(string d);
  [UnmanagedFunctionPointer(CallingConvention.Cdecl)] public delegate IntPtr Lock(IntPtr o, IntPtr planes);
  [UnmanagedFunctionPointer(CallingConvention.Cdecl)] public delegate void Unlock(IntPtr o, IntPtr pic, IntPtr planes);
  [UnmanagedFunctionPointer(CallingConvention.Cdecl)] public delegate void Show(IntPtr o, IntPtr pic);
  const CallingConvention C = CallingConvention.Cdecl;
  [DllImport("libvlc", CallingConvention=C)] static extern IntPtr libvlc_new(int n, [MarshalAs(UnmanagedType.LPArray, ArraySubType=UnmanagedType.LPStr)] string[] a);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_release(IntPtr i);
  [DllImport("libvlc", CallingConvention=C)] static extern IntPtr libvlc_media_new_path(IntPtr i, byte[] p);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_media_release(IntPtr m);
  [DllImport("libvlc", CallingConvention=C)] static extern IntPtr libvlc_media_player_new_from_media(IntPtr m);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_media_player_release(IntPtr p);
  [DllImport("libvlc", CallingConvention=C)] static extern int libvlc_media_player_play(IntPtr p);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_media_player_stop(IntPtr p);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_video_set_callbacks(IntPtr p, Lock l, Unlock u, Show s, IntPtr o);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_video_set_format(IntPtr p, [MarshalAs(UnmanagedType.LPStr)] string c, uint w, uint h, uint pitch);
  [DllImport("libvlc", CallingConvention=C)] static extern void libvlc_media_add_option(IntPtr m, [MarshalAs(UnmanagedType.LPStr)] string o);
  static int shown; static IntPtr[] buf = new IntPtr[3];
  static Lock l = delegate(IntPtr o, IntPtr pl) { for (int k = 0; k < 3; k++) Marshal.WriteIntPtr(pl, k * IntPtr.Size, buf[k]); return IntPtr.Zero; };
  static Unlock u = delegate(IntPtr o, IntPtr a, IntPtr b) { };
  static Show s = delegate(IntPtr o, IntPtr a) { Interlocked.Increment(ref shown); };
  public static double Fps, Cpu; public static string Gpu = "";
  public static bool Run(string file, string hw, string chroma, int w, int h, int sec, string log, Func<string> gpu) {
    int pitch = chroma == "RV32" ? w * 4 : chroma == "P010" ? w * 2 : w;
    for (int k = 0; k < 3; k++) { buf[k] = Marshal.AllocHGlobal(pitch * (h + 64) + 4096); }
    string[] a = { "--no-audio", "--no-video-title-show", "--no-osd", "--file-logging", "--logfile=" + log, "--logmode=text", "--log-verbose=2", "--verbose=2" };
    IntPtr i = libvlc_new(a.Length, a); if (i == IntPtr.Zero) return false;
    byte[] path = System.Text.Encoding.UTF8.GetBytes(file + "\0");
    IntPtr m = libvlc_media_new_path(i, path); libvlc_media_add_option(m, ":avcodec-hw=" + hw); IntPtr p = libvlc_media_player_new_from_media(m); libvlc_media_release(m);
    libvlc_video_set_callbacks(p, l, u, s, IntPtr.Zero); libvlc_video_set_format(p, chroma, (uint)w, (uint)h, (uint)pitch);
    libvlc_media_player_play(p); Thread.Sleep(2500);
    var me = System.Diagnostics.Process.GetCurrentProcess(); me.Refresh(); var c0 = me.TotalProcessorTime; int f0 = shown; var t0 = DateTime.UtcNow;
    Thread.Sleep(sec * 500); Gpu = gpu(); Thread.Sleep(sec * 500);
    me.Refresh(); double dt = (DateTime.UtcNow - t0).TotalSeconds; Fps = (shown - f0) / dt; Cpu = (me.TotalProcessorTime - c0).TotalSeconds / dt / Environment.ProcessorCount * 100;
    libvlc_media_player_stop(p); libvlc_media_player_release(p); libvlc_release(i);
    for (int k = 0; k < 3; k++) Marshal.FreeHGlobal(buf[k]);
    return true;
  }
}
'@
[void][V]::SetDllDirectory($Vlc)
$gpu = [Func[string]] {
  try {
    $s = (Get-Counter '\GPU Engine(*)\Utilization Percentage' -ErrorAction Stop).CounterSamples | Where-Object { $_.InstanceName -like "pid_$($PID)_*" }
    $r = $s | Group-Object { ($_.InstanceName -split 'engtype_')[-1] + ' ' + ($_.InstanceName -split '_')[4] } | ForEach-Object { $v = ($_.Group | Measure-Object CookedValue -Sum).Sum; if ($v -ge 0.5) { "{0} {1:N0}%" -f $_.Name, $v } }
    ($r -join '; ')
  } catch { "không đo được" }
}
$out = "$here\ket-qua.txt"; $logs = "$here\log"; New-Item -ItemType Directory -Force $logs | Out-Null
function Ghi($s) { Write-Host $s; Add-Content -Path $out -Value $s -Encoding UTF8 }
Set-Content -Path $out -Value "" -Encoding UTF8
Ghi ("Máy: " + ((Get-CimInstance Win32_VideoController | ForEach-Object { "$($_.Name) [$($_.CurrentHorizontalResolution)x$($_.CurrentVerticalResolution) @$($_.CurrentRefreshRate)]" }) -join ' | ') + " · CPU " + (Get-CimInstance Win32_Processor).Name)
$n = 0
foreach ($clip in "h264-4k.mp4", "hevc10-4k.mp4") {
  Ghi "`n== $clip"
  # libvlc_video_set_callbacks tự đặt avcodec-hw=none cho trình phát; đặt theo từng phim thì thắng (HANDOFF mục 43)
  foreach ($t in @(@("none","RV32",3840,2160), @("any","RV32",3840,2160), @("d3d11va","NV12",3840,2160), @("dxva2","NV12",3840,2160), @("dxva2","RV32",3840,2160), @("d3d11va","P010",3840,2160), @("dxva2","P010",3840,2160))) {
    if ($t[1] -eq "P010" -and $clip -notlike "hevc10*") { continue }
    $n++; $log = "$logs\{0:00}-{1}-{2}-{3}-{4}.txt" -f $n, ($clip -replace '-.*'), $t[0], $t[1], $t[2]
    if (Test-Path $log) { Remove-Item $log }
    try { $good = [V]::Run("$here\$clip", $t[0], $t[1], $t[2], $t[3], $Giay, $log, $gpu) } catch { $good = $false; Ghi "   lỗi: $_" }
    $txt = if (Test-Path $log) { Get-Content $log -Encoding UTF8 } else { @() }
    $use = ($txt | Select-String 'Using (.+) for hardware decoding' | Select-Object -Last 1); $use = if ($use) { "card: " + $use.Matches[0].Groups[1].Value } else { "CPU giải mã" }
    Ghi ("{0,-8} {1} {2}x{3} · {4,5:N1} hình/giây · CPU {5,4:N0}% · {6} · {7}" -f $t[0], $t[1], $t[2], $t[3], [V]::Fps, [V]::Cpu, $use, [V]::Gpu)
    $bad = $txt | Select-String 'error|Failed|cannot|too late|unsupported|hw decoder module' | Where-Object { $_.Line -notmatch 'mmdevice|directory-extractor|set on top|audio' } | ForEach-Object { $_.Line.Trim() } | Group-Object { $_ -replace '\d+','#' } | Select-Object -First 6 | ForEach-Object { "      ($($_.Count)x) " + $_.Group[0].Substring(0, [Math]::Min(170, $_.Group[0].Length)) }
    foreach ($b in $bad) { Add-Content -Path $out -Value $b -Encoding UTF8 }
  }
}
Ghi "`nXong. Gửi file ket-qua.txt cho Claude."
