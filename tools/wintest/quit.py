"""Đo PlayerM mất bao lâu để thoát hẳn sau khi bấm đóng; quá 5 giây thì in các luồng đang chạy (HANDOFF mục 44)."""
import json, os, subprocess, sys, time
import psutil, pyautogui, win32con, win32gui, win32process
pyautogui.FAILSAFE = False
APP = os.path.abspath(sys.argv[1]); EXE = os.path.join(APP, "PlayerM.exe"); FILM = os.path.abspath("vid/phim-a.mp4")
DATA = os.path.join(os.environ["LOCALAPPDATA"], "PlayerM"); SET = os.path.join(DATA, "settings.json")
JCMD = os.path.join(os.environ.get("JAVA_HOME_17_X64") or os.environ["JAVA_HOME"], "bin", "jcmd.exe")
os.makedirs(DATA, exist_ok=True)

def procs(names=("playerm.exe",)): return [p for p in psutil.process_iter(["name", "pid"]) if (p.info["name"] or "").lower() in names]
def win():
    pids = {p.info["pid"] for p in procs()}; r = []
    def cb(h, _):
        if win32gui.IsWindowVisible(h) and win32process.GetWindowThreadProcessId(h)[1] in pids and win32gui.GetWindowText(h).startswith("PlayerM"): r.append(h)
    win32gui.EnumWindows(cb, None); return r[0] if r else None

def run(name, film, ai, extra, play):
    s = {"folders": [os.path.abspath("vid")], "volume": 30, "aiMode": "hear", "aiAsr": "sensevoice", "aiTarget": "vi", "aiTranslator": "hy-mt3", "aiGpuCard": "cpu", "aiAsrCard": "0", "aiDenoise": "0", **extra}
    json.dump(s, open(SET, "w", encoding="utf-8"))
    subprocess.Popen([EXE] + ([FILM] if film else []), cwd=APP)
    e = time.time() + 40
    while not win() and time.time() < e: time.sleep(.3)
    time.sleep(5); h = win(); l, t, r, b = win32gui.GetWindowRect(h)
    if ai: pyautogui.click((l + r) // 2 + 100, (t + b) // 2 - 60); time.sleep(1); pyautogui.press("space"); time.sleep(.5); pyautogui.hotkey("alt", "i")
    time.sleep(play)
    side = [p.info["name"] for p in procs(("javaw.exe", "java.exe", "llama-server.exe", "ffmpeg.exe"))]
    t0 = time.time(); win32gui.PostMessage(h, win32con.WM_CLOSE, 0, 0); dumped = set(); gone_side = None
    while procs() and time.time() - t0 < 45:
        d = time.time() - t0
        if gone_side is None and not procs(("javaw.exe", "llama-server.exe")): gone_side = round(d, 1)
        for at in (5, 15, 35):
            if d > at and at not in dumped:
                dumped.add(at); p = max(procs(), key=lambda x: x.memory_info().rss, default=None)
                if p: print(f"--- luồng sau {at} giây, CPU {p.cpu_times().user:.1f}", flush=True); print(subprocess.run([JCMD, str(p.pid), "Thread.print"], capture_output=True, text=True, errors="replace").stdout, flush=True)
        time.sleep(.1)
    left = procs(); d = time.time() - t0
    print(f"KQ {name}: {'KHÔNG THOÁT' if left else f'{d:.1f} giây'} · kèm {side} hết sau {gone_side}", flush=True)
    for p in procs(("playerm.exe", "javaw.exe", "llama-server.exe")):
        try: p.kill()
        except Exception: pass
    time.sleep(2)

for i in range(3):
    run(f"{i} chưa mở phim", False, False, {}, 2)
    run(f"{i} đang phát", True, False, {}, 6)
    run(f"{i} đang phát, tắt giải mã card", True, False, {"hwDecode": "0"}, 6)
    run(f"{i} phụ đề AI 15s", True, True, {}, 15)
    run(f"{i} phụ đề AI 60s", True, True, {}, 60)
