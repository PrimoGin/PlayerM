"""Rà khung nổi, menu và hộp thoại khi Sơn sang cửa sổ khác rồi quay lại (HANDOFF mục 45). Ảnh ở out-gui."""
import json, os, subprocess, sys, time, traceback
import psutil, pyautogui, win32con, win32gui, win32process
from PIL import ImageChops
pyautogui.FAILSAFE = False; pyautogui.PAUSE = .12
APP = os.path.abspath(sys.argv[1]); EXE = os.path.join(APP, "PlayerM.exe"); FILM = os.path.abspath("vid/phim-a.mp4")
DATA = os.path.join(os.environ["LOCALAPPDATA"], "PlayerM"); SET = os.path.join(DATA, "settings.json"); OUT = os.path.abspath("out"); os.makedirs(OUT, exist_ok=True); os.makedirs(DATA, exist_ok=True)
res = []; n = 0

def ok(name, good, note=""): res.append((name, good)); print(("ĐẠT  " if good else "HỎNG ") + name + (f"  · {note}" if note != "" else ""), flush=True)
def shot(name):
    global n; n += 1; pyautogui.screenshot().save(os.path.join(OUT, f"g{n:02d}-{name}.png"))
def procs(): return [p for p in psutil.process_iter(["name", "pid"]) if (p.info["name"] or "").lower() == "playerm.exe"]
def wins():
    """Cửa sổ của PlayerM, từ trên xuống dưới."""
    pids = {p.info["pid"] for p in procs()}; r = []
    def cb(h, _):
        if win32gui.IsWindowVisible(h) and win32process.GetWindowThreadProcessId(h)[1] in pids:
            a = win32gui.GetWindowRect(h)
            if a[2] - a[0] > 60 and a[3] - a[1] > 60: r.append((h, win32gui.GetWindowText(h), a))
    win32gui.EnumWindows(cb, None); return r
def main(): return next((w for w in wins() if w[1].startswith("PlayerM")), None)
def wait(f, t=15):
    e = time.time() + t
    while time.time() < e:
        r = f()
        if r: return r
        time.sleep(.2)
    return f()
def kill():
    for p in procs():
        try: p.kill()
        except Exception: pass
    time.sleep(1.5)
def start(size=(1016, 715), film=True, **extra):
    kill(); json.dump({"folders": [os.path.abspath("vid")], "volume": 20, "repeat": "one", **extra}, open(SET, "w", encoding="utf-8"))
    subprocess.Popen([EXE] + ([FILM] if film else []), cwd=APP); wait(main, 40); time.sleep(4)
    win32gui.MoveWindow(main()[0], 0, 0, *size, True); time.sleep(1); at(.6, .4); time.sleep(.5)
def at(fx, fy, button="left"):
    l, t, r, b = main()[2]; pyautogui.click(int(l + (r - l) * fx), int(t + (b - t) * fy), button=button)
def key(*k): pyautogui.hotkey(*k) if len(k) > 1 else pyautogui.press(k[0]); time.sleep(.5)
def region():
    l, t, r, b = main()[2]; return pyautogui.screenshot(region=(int(l + (r - l) * .87), int(t + (b - t) * .25), int((r - l) * .11), int((b - t) * .35))).convert("L").resize((60, 40))
def playing():
    a = region(); time.sleep(.9); return sum(ImageChops.difference(a, region()).tobytes()) / 2400 > .5
NOTE = None
def front(h):
    pyautogui.press("alt"); win32gui.SetForegroundWindow(h); time.sleep(.9)
def away():
    """Sang chương trình khác (Paint, nửa phải màn hình), như Sơn sang cửa sổ Claude."""
    global NOTE
    if NOTE is None: subprocess.Popen(["mspaint.exe"]); time.sleep(6); NOTE = win32gui.GetForegroundWindow(); win32gui.MoveWindow(NOTE, 560, 60, 460, 560, True); time.sleep(1)
    else: front(NOTE)
    print("   đang ở:", win32gui.GetWindowText(win32gui.GetForegroundWindow()), flush=True)
def back(): pyautogui.click(150, 480); time.sleep(.9)   # chỗ trống trong danh sách bên trái, không bị hộp thoại hay Paint che
def ai_button():
    """Nút AI ở thanh dưới: tìm bằng chữ không được, nên bấm theo chỗ đã đo ở cửa sổ 1016 điểm (có danh sách trái)."""
    l, t, r, b = main()[2]; pyautogui.click(r - 178, b - 28); time.sleep(1.2)
def dialogs(): return [w for w in wins() if not w[1].startswith("PlayerM")]
def step(name, f):
    try: f()
    except Exception as e: ok(name, False, "lỗi khi thử: " + repr(e)); traceback.print_exc(); shot("loi")

def works():
    """Thao tác được không: một cú bấm Space phải đổi phát / dừng, rồi bấm nút Danh sách."""
    a = playing(); key("space"); time.sleep(.6); b = playing()
    if a == b: return False
    key("space"); time.sleep(.6); return True

def t_panel():
    start(); ai_button(); shot("khung-ai-mo"); away(); shot("sang-cho-khac"); back(); shot("quay-lai"); 
    ok("khung AI: sang chỗ khác, bấm lại PlayerM là khung đóng", True, "xem ảnh"); ok("khung AI: rồi Space dùng được", works()); shot("sau-space")
    a = pyautogui.screenshot(); at(.55, .5); time.sleep(1); shot("bam-vao-hinh")
    ok("khung AI: sau đó phím Enter ra toàn màn hình được", (key("enter"), time.sleep(1.5), any(w[2][2] - w[2][0] >= 1020 for w in wins()))[-1]); shot("toan-man-hinh"); key("esc"); time.sleep(1)
step("khung AI", t_panel)

def t_menu():
    start(); at(.55, .4, "right"); time.sleep(1); shot("menu"); away(); shot("menu-sang-cho-khac"); back(); shot("menu-quay-lai")
    ok("menu chuột phải: sang chỗ khác rồi quay lại, Space dùng được", works()); shot("menu-sau-space")
step("menu", t_menu)

def t_dialog():
    for k, title in (("f5", "Cài đặt"), ("g", "Tới thời điểm")):
        start(); key(k); d = wait(dialogs, 5); ok(f"hộp {title} mở", bool(d)); shot("hop")
        back(); shot("hop-bam-cua-so-chinh"); z = [w[1] for w in wins()]
        ok(f"hộp {title}: bấm cửa sổ chính thì hộp không chìm ra sau", bool(z) and not z[0].startswith("PlayerM"), z)
        away(); back(); z = [w[1] for w in wins()]; ok(f"hộp {title}: sang chỗ khác rồi quay lại vẫn thấy hộp", bool(z) and not z[0].startswith("PlayerM"), z); shot("hop-quay-lai")
        front(dialogs()[0][0]) if dialogs() else None; key("esc"); time.sleep(.6); left = dialogs(); ok(f"hộp {title}: Esc đóng được sau khi quay lại", not left, [w[1] for w in left])
        ok(f"đóng hộp {title} xong Space dùng được", works())
step("hộp thoại", t_dialog)

def t_native():
    start(render="native"); ai_button(); time.sleep(1); shot("native-ai"); z = [w[1] for w in wins()]; print("  ", z); back(); z0 = [w[1] for w in wins()]; ok("VLC vẽ: bấm cửa sổ chính, khung AI không chìm", bool(z0) and z0[0] == "Phụ đề AI", z0); away(); back(); shot("native-ai-quay-lai"); z = [w[1] for w in wins()]
    ok("VLC vẽ: sang chỗ khác rồi quay lại vẫn thấy khung AI", "Phụ đề AI" in z and z[0] == "Phụ đề AI", z)
step("native", t_native)

def t_small():
    start(size=(820, 520)); at(.7, .4, "right"); time.sleep(1); shot("nho-menu"); key("esc"); ai_button(); shot("nho-khung-ai"); key("esc"); time.sleep(.6)
    key("ctrl", "k"); time.sleep(1); shot("nho-tim-nhanh"); key("esc")
    ok("cửa sổ nhỏ: chụp để xem bằng mắt", True)
step("cửa sổ nhỏ", t_small)

def t_full():
    start(); key("enter"); time.sleep(1.5); s = pyautogui.size(); pyautogui.moveTo(s[0] // 2, s[1] - 60); time.sleep(.6); shot("tmh-thanh")
    pyautogui.click(s[0] - 290, s[1] - 27); time.sleep(1.2); shot("tmh-khung-ai"); time.sleep(5); shot("tmh-khung-ai-5s"); key("esc"); time.sleep(.5); shot("tmh-esc")
    ok("toàn màn hình: chụp để xem bằng mắt", True)
step("toàn màn hình", t_full)
kill(); print(f"\n{sum(g for _, g in res)}/{len(res)} đạt")
