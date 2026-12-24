"""Mở phim, bấm vài phím, đóng, lặp nhiều lần để bắt lần app không thoát hẳn; bắt được thì in luồng Java và luồng gốc (HANDOFF mục 48f)."""
import glob, json, os, subprocess, sys, time
import psutil, pyautogui, win32con, win32gui, win32process
pyautogui.FAILSAFE = False
APP = os.path.abspath(sys.argv[1]); EXE = os.path.join(APP, "PlayerM.exe"); FILM = os.path.abspath("vid/tap/tap-1.mkv"); N = int(sys.argv[2])
DATA = os.path.join(os.environ["LOCALAPPDATA"], "PlayerM"); SET = os.path.join(DATA, "settings.json"); STUCK = os.path.join(DATA, "exit-stuck.txt")
JCMD = os.path.join(os.environ.get("JAVA_HOME_17_X64") or os.environ["JAVA_HOME"], "bin", "jcmd.exe")
CDB = next(iter(glob.glob(r"C:\Program Files (x86)\Windows Kits\10\Debuggers\x64\cdb.exe")), None); print("cdb:", CDB)
os.makedirs(DATA, exist_ok=True)
def procs(): return [p for p in psutil.process_iter(["name", "pid"]) if (p.info["name"] or "").lower() == "playerm.exe"]
def win():
    pids = {p.info["pid"] for p in procs()}; r = []
    def cb(h, _):
        if win32gui.IsWindowVisible(h) and win32process.GetWindowThreadProcessId(h)[1] in pids and win32gui.GetWindowText(h).startswith("PlayerM"): r.append(h)
    win32gui.EnumWindows(cb, None); return r[0] if r else None
def key(k): pyautogui.press(k); time.sleep(.4)
times, bad = [], 0
for i in range(N):
    json.dump({"folders": [os.path.abspath("vid")], "volume": 30, **({"render": "native"} if i % 5 == 4 else {})}, open(SET, "w", encoding="utf-8"))
    if os.path.exists(STUCK): os.remove(STUCK)
    subprocess.Popen([EXE, FILM], cwd=APP); e = time.time() + 40
    while not win() and time.time() < e: time.sleep(.3)
    time.sleep(4); h = win(); l, t, r, b = win32gui.GetWindowRect(h); pyautogui.click((l + r) // 2 + 100, (t + b) // 2 - 60); time.sleep(.6)
    for k in ("right", "right", "right", "right"): key(k)
    if i % 2: time.sleep(1); key("s"); time.sleep(1); key("["); time.sleep(2); key("]"); time.sleep(3 + i % 3)
    t0 = time.time(); win32gui.PostMessage(h, win32con.WM_CLOSE, 0, 0); seen = False
    while procs() and time.time() - t0 < 20:
        if time.time() - t0 > 9 and not seen:
            seen = True; bad += 1
            for p in procs():
                print(f"--- lần {i}: pid {p.pid}, {p.num_threads()} luồng, cha {p.ppid()}, cửa sổ {win()}, exit-stuck {os.path.exists(STUCK)}", flush=True)
                if CDB: print(subprocess.run([CDB, "-pv", "-p", str(p.pid), "-c", "~*k 30;q"], capture_output=True, text=True, errors="replace", timeout=90).stdout[-12000:], flush=True)
            if os.path.exists(STUCK): print(open(STUCK, encoding="utf-8", errors="replace").read()[:6000], flush=True)
        time.sleep(.1)
    d = time.time() - t0; times.append(round(d, 1)); print(f"lần {i}: {'KHÔNG THOÁT' if procs() else f'{d:.1f} giây'}", flush=True)
    for p in procs():
        try: p.kill()
        except Exception: pass
    time.sleep(1)
print("KQ kẹt", bad, "/", N, "· lâu nhất", max(times), "·", times)
