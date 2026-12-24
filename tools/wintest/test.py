"""Chạy PlayerM thật trên máy Windows của GitHub: bấm phím, bấm chuột, kéo thả, chụp màn hình (HANDOFF mục 36)."""
import json, os, shutil, subprocess, sys, time, traceback
import psutil, pyautogui, win32con, win32gui, win32process
pyautogui.FAILSAFE = False
pyautogui.PAUSE = 0.15
APP = os.path.abspath(sys.argv[1]); EXE = os.path.join(APP, "PlayerM.exe")
VID = os.path.abspath("vid"); OUT = os.path.abspath("out"); os.makedirs(OUT, exist_ok=True)
DATA = os.path.join(os.environ["LOCALAPPDATA"], "PlayerM")
HERE = os.path.dirname(os.path.abspath(__file__))
WITH_AI = "ai" in sys.argv[2:]
results = []
n = 0

def ok(name, good, note=""):
    results.append((name, good, note)); print(("ĐẠT  " if good else "HỎNG ") + name + ("  · " + str(note) if note != "" else ""), flush=True)

def shot(name):
    global n; n += 1
    im = pyautogui.screenshot(); im.save(os.path.join(OUT, f"{n:02d}-{name}.png")); return im

def procs():
    return [p for p in psutil.process_iter(["name", "pid"]) if (p.info["name"] or "").lower() == "playerm.exe"]

def wins(title=None):
    pids = {p.info["pid"] for p in procs()}; for_ = []
    def cb(h, _):
        if win32gui.IsWindowVisible(h) and win32process.GetWindowThreadProcessId(h)[1] in pids:
            t = win32gui.GetWindowText(h); l, tt, r, b = win32gui.GetWindowRect(h)
            if r - l > 60 and b - tt > 60: for_.append((h, t, l, tt, r, b))
    win32gui.EnumWindows(cb, None)
    return [w for w in for_ if title is None or title in w[1]]

def main_win(): 
    w = [w for w in wins() if w[1].startswith("PlayerM")]
    return w[0] if w else None

def wait(f, t=20):
    e = time.time() + t
    while time.time() < e:
        r = f()
        if r: return r
        time.sleep(.25)
    return f()

def click(fx, fy, button="left"):
    h, _, l, t, r, b = main_win(); pyautogui.click(int(l + (r - l) * fx), int(t + (b - t) * fy), button=button)

def key(*k): pyautogui.hotkey(*k) if len(k) > 1 else pyautogui.press(k[0]); time.sleep(.5)

def settings():
    try: return json.load(open(os.path.join(DATA, "settings.json"), encoding="utf-8"))
    except Exception: return {}

def region():
    """Phần hình video (giữa khung), để so phim đang chạy hay đứng."""
    h, _, l, t, r, b = main_win(); w = r - l; hh = b - t
    return pyautogui.screenshot(region=(int(l + w * .45), int(t + hh * .3), int(w * .4), int(hh * .25))).convert("L").resize((80, 40))

def moving():
    a = region(); time.sleep(.9); c = region()
    d = sum(abs(x - y) for x, y in zip(a.tobytes(), c.tobytes())) / 3200
    return d > .6, round(d, 2)

def place(w=1016, h=715):
    m = main_win()
    if m: win32gui.MoveWindow(m[0], 0, 0, w, h, True); time.sleep(1.2)

def start(*args):
    subprocess.Popen([EXE, *args], cwd=APP); r = wait(main_win, 40); time.sleep(3); place(); return r

def run_box(path):
    """Mở như người dùng nhấp đúp: qua hộp Run của Windows, nên tiến trình mới có quyền lên trước."""
    pyautogui.hotkey("win", "r"); time.sleep(1.5); pyautogui.write(f'"{EXE}" "{path}"', interval=.01); pyautogui.press("enter"); time.sleep(7)

def on_top(title):
    w = wins(title)
    if not w: return False
    h, _, l, t, r, b = w[0]; return win32gui.GetAncestor(win32gui.WindowFromPoint(((l + r) // 2, (t + b) // 2)), win32con.GA_ROOT) == h

ONLY = next((a[4:] for a in sys.argv[2:] if a.startswith("chi:")), "")

def step(name, f):
    if ONLY and ONLY not in name: return
    try: f()
    except Exception as e:
        ok(name, False, "lỗi khi thử: " + repr(e)); traceback.print_exc(); shot("loi-" + name.replace(" ", "-")[:30])

def kill():
    for p in procs():
        try: p.kill()
        except Exception: pass
    time.sleep(2)

A, B = os.path.join(VID, "phim-a.mp4"), os.path.join(VID, "phim-b.mp4")
os.makedirs(DATA, exist_ok=True)
json.dump({"folders": [VID], "volume": 30}, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))

def t_open():
    t0 = time.time(); w = start(); ok("mở app", bool(w), f"{time.time() - t0 - 3:.1f} giây, cửa sổ {w and w[2:]}"); shot("mo-app")
step("mở app", t_open)

def t_second():
    run_box(A)
    k = [x for x in wins() if x[1].startswith("PlayerM")]
    ok("mở file khi app đang mở: vẫn một cửa sổ", len(k) == 1 and len(procs()) <= 2, f"{len(k)} cửa sổ, {len(procs())} tiến trình")
    ok("phim được phát trong cửa sổ đó", "phim-a" in k[0][1] and moving()[0], k[0][1]); shot("mo-bang-playerm")
step("mở bằng PlayerM", t_second)

def t_space():
    fg = win32gui.GetForegroundWindow(); who = win32gui.GetWindowText(fg)
    key("space"); time.sleep(.8); m = moving(); shot("space-ngay-1"); key("space"); time.sleep(.8); m2 = moving(); shot("space-ngay-2")
    ok("vừa mở từ Windows: cửa sổ PlayerM đang ở trước", fg == (main_win() or [0])[0], who)
    ok("vừa mở từ Windows, chưa bấm chuột: Space dừng / phát được ngay", not m[0] and m2[0], f"dừng {m[1]}, phát {m2[1]}")
step("Space", t_space)

def t_find():
    key("ctrl", "f"); pyautogui.write("phim", interval=.05); time.sleep(.5); shot("ctrl-f")
    click(.65, .4); time.sleep(1.2); m0 = moving()[0]; key("space"); time.sleep(.8); m = moving()
    ok("gõ ô tìm, bấm lên video, Space vẫn dừng phim", m0 != m[0], f"trước {m0}, sau {m}"); shot("sau-space")
    if not m[0]: key("space")
    key("tab"); key("tab"); time.sleep(.8); m0 = moving()[0]; key("space"); time.sleep(.8); m1 = moving()[0]
    ok("ẩn / hiện danh sách không giành con trỏ", m0 != m1)
    if not m1: key("space")
step("Ctrl+F", t_find)

def dialogs(): return [w for w in wins() if not w[1].startswith("PlayerM")]

def t_dialog():
    key("ctrl", "t"); key("f5"); w = wait(lambda: wins("Cài đặt"), 8); time.sleep(1); shot("cai-dat-luon-nam-tren")
    good = False
    if w:
        h, _, l, t, r, b = w[0]; top = win32gui.GetAncestor(win32gui.WindowFromPoint(((l + r) // 2, (t + b) // 2)), win32con.GA_ROOT); good = top == h
    ok("hộp Cài đặt nằm trên khi 'luôn nằm trên'", good, w and w[0][2:]); key("esc"); time.sleep(.6)
    ok("Esc đóng hộp thoại", not wins("Cài đặt")); click(.65, .4); key("ctrl", "t")
step("hộp thoại", t_dialog)

def t_picker():
    key("f3"); w = wait(lambda: wins("Mở video"), 8); time.sleep(1.2); shot("hop-chon-file"); ok("hộp chọn file hiện", bool(w))
    if w:
        h, _, l, t, r, b = w[0]; pyautogui.click(l + 200, t + 75); key("ctrl", "a"); pyautogui.write(B, interval=.01); key("enter"); time.sleep(5)
        ok("gõ đường dẫn + Enter thì phát", "phim-b" in main_win()[1], main_win()[1])
step("hộp chọn file", t_picker)

def t_jump():
    click(.65, .4); time.sleep(.6); key("g"); w = wait(lambda: wins("Tới thời điểm"), 8); time.sleep(.6)
    pyautogui.write("0:20", interval=.05); time.sleep(.2); shot("toi-thoi-diem"); key("enter"); time.sleep(1.5)
    ok("G: gõ giờ + Enter", bool(w) and not wins("Tới thời điểm")); shot("sau-khi-toi-0-20")
step("G", t_jump)

def t_menu():
    click(.55, .35, "right"); time.sleep(1); shot("menu-1"); click(.93, .55, "right"); time.sleep(1); shot("menu-2-cho-khac"); key("esc")
step("menu", t_menu)

def drag(to_x, to_y, name):
    keep = os.path.join(VID, "keo.mp4"); shutil.copy(A, keep); res = os.path.join(OUT, name + ".txt")
    p = subprocess.Popen(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-STA", "-File", os.path.join(HERE, "dragsrc.ps1"), "-File", keep, "-Out", res, "-X", "700", "-Y", "620"])
    time.sleep(6); pyautogui.moveTo(760, 650); pyautogui.mouseDown(); time.sleep(.4)
    for i in range(1, 16): pyautogui.moveTo(760 + (to_x - 760) * i // 15, 650 + (to_y - 650) * i // 15); time.sleep(.06)
    time.sleep(.8); shot(name + "-dang-keo"); pyautogui.mouseUp(); time.sleep(6)
    eff = open(res).read().strip() if os.path.exists(res) else "(chưa thả)"; p.kill()
    ws = " | ".join(w[1] for w in wins()); shot(name + "-da-tha")
    ok(name + ": nhận file và phát", "keo" in ws, ws); ok(name + ": chỉ chép, file gốc còn", eff == "Copy" and os.path.exists(keep), eff)
step("kéo thả", lambda: drag(600, 250, "keo-tha"))

def t_full():
    click(.65, .4); time.sleep(.5); key("enter"); time.sleep(2.5); shot("toan-man-hinh")
    big = [w for w in wins() if w[4] - w[2] >= pyautogui.size()[0] - 2 and w[5] - w[3] >= pyautogui.size()[1] - 2]; ok("Enter: toàn màn hình", bool(big), pyautogui.size())
    key("f5"); time.sleep(1.5); shot("cai-dat-toan-man-hinh"); full = lambda: any(w[4] - w[2] >= pyautogui.size()[0] - 2 and w[5] - w[3] >= pyautogui.size()[1] - 2 for w in wins())
    ok("toàn màn hình: hộp thoại nằm trên, phim không bị thu nhỏ", on_top("Cài đặt") and full()); key("esc"); time.sleep(.8)
    drag(500, 300, "keo-tha-toan-man-hinh"); ok("kéo thả xong vẫn toàn màn hình", full()); key("esc"); time.sleep(1.5); shot("thoat-toan-man-hinh")
step("toàn màn hình", t_full)

def t_end():
    subprocess.Popen([EXE, os.path.join(VID, "rieng", "ngan.mp4")], cwd=APP); time.sleep(4); place(); click(.65, .4); time.sleep(9); a = moving(); key("space"); time.sleep(2); b = moving()
    ok("phim hết, Space phát lại", not a[0] and b[0], f"hết {a}, phát lại {b}"); shot("phat-lai")
step("phát lại", t_end)

def t_preview():
    subprocess.Popen([EXE, A], cwd=APP); time.sleep(5); h, _, l, t, r, b = main_win(); y = b - 71
    for i, f in enumerate((.45, .75, .93)): pyautogui.moveTo(int(l + (r - l) * f), y); time.sleep(.2); pyautogui.moveRel(2, 0); time.sleep(1.8); shot(f"xem-truoc-{i + 1}")
step("ảnh xem trước", t_preview)

def awake():
    """Yêu cầu giữ màn hình đang bật (powercfg /requests, máy GitHub chạy quyền quản trị): có PlayerM ở mục DISPLAY không."""
    out = subprocess.run(["powercfg", "/requests"], capture_output=True, text=True, errors="replace").stdout
    return "playerm" in out.split("SYSTEM:")[0].lower(), " ".join(out.split())[:160]

def t_awake():
    subprocess.Popen([EXE, A], cwd=APP); time.sleep(6); place(); click(.65, .4); time.sleep(.8)
    if not moving()[0]: key("space"); time.sleep(.8)
    a = awake(); key("space"); time.sleep(1); b = awake(); key("space")
    ok("đang phát thì giữ màn hình sáng, dừng thì thôi", a[0] and not b[0], f"phát: {a[1]} | dừng: {b[0]}")
step("giữ màn hình sáng", t_awake)

def t_wheel():
    h, _, l, t, r, b = main_win(); v0 = settings().get("volume"); pyautogui.moveTo(int(l + (r - l) * .6), b - 71); time.sleep(.4); shot("lan-thanh-tua-truoc")
    for _ in range(4): pyautogui.scroll(120); time.sleep(.3)
    time.sleep(.6); shot("lan-thanh-tua-sau"); v1 = settings().get("volume"); ok("lăn chuột trên thanh tua không đổi âm lượng", v0 == v1, f"{v0} → {v1}")
    click(.65, .4); time.sleep(.6); pyautogui.scroll(120); time.sleep(.6); v2 = settings().get("volume"); ok("lăn chuột trên hình vẫn đổi âm lượng", v2 != v1, f"{v1} → {v2}"); shot("am-luong")
step("lăn chuột", t_wheel)

def t_palette():
    """Mở ô tìm nhanh 12 lần liền: lần nào phím cũng phải vào ô (mục 52)."""
    import pyperclip; n = 0
    for i in range(12):
        click(.65, .4); key("ctrl", "k"); time.sleep(.6); pyperclip.copy("Phím tắt"); key("ctrl", "v"); time.sleep(.4); key("enter"); w = wait(lambda: wins("Phím tắt"), 4); n += bool(w); time.sleep(.3); key("esc"); time.sleep(.4)
        if not w: shot(f"tim-nhanh-hong-{i}"); key("esc"); time.sleep(.4)
    ok("ô tìm nhanh nhận phím cả 12 lần", n == 12, f"{n}/12")
step("ô tìm nhanh", t_palette)

def t_look():
    click(.65, .4); key("ctrl", "k"); time.sleep(.6)
    import pyperclip; pyperclip.copy("Kiểu chữ"); key("ctrl", "v"); time.sleep(.6); key("enter"); w = wait(lambda: wins("Kiểu chữ"), 6); time.sleep(.8); shot("kieu-chu"); ok("hộp Kiểu chữ mở từ ô tìm nhanh", bool(w))
    if w:
        h, _, l, t, r, b = w[0]; pyautogui.moveTo(l + 200, t + 210); pyautogui.dragTo(l + 330, t + 210, .5, button="left"); pyautogui.click(l + 181, t + 330); time.sleep(.6); shot("kieu-chu-da-doi"); key("esc")
    a0 = settings().get("subStyle"); key("alt", "pageup"); key("alt", "up"); a1 = settings().get("subStyle"); ok("đổi kiểu chữ và phím Alt+PgUp, Alt+↑ được lưu", bool(a1) and a0 != a1, f"{a0} → {a1}")
step("kiểu chữ", t_look); key("esc"); key("esc")

def t_resume():
    subprocess.Popen([EXE, A], cwd=APP); time.sleep(6); place(); click(.65, .4); time.sleep(.6); key("backspace"); time.sleep(45); shot("truoc-khi-tat-ngang"); kill(); r = settings().get("resume", {})
    ok("tắt ngang vẫn nhớ chỗ xem dở", any("phim-a" in k and v > 15000 for k, v in r.items()), r)
step("tắt ngang", t_resume)

def t_reopen():
    start(); w = main_win(); win32gui.PostMessage(w[0], win32con.WM_CLOSE, 0, 0); time.sleep(.15); subprocess.Popen([EXE], cwd=APP); time.sleep(14)
    ok("đóng rồi mở lại ngay vẫn hiện", bool(main_win()), f"{len(procs())} tiến trình"); shot("mo-lai-ngay")
step("mở lại ngay", t_reopen)

def cpu(path, sec=12):
    subprocess.Popen([EXE, path], cwd=APP); time.sleep(8); p = max(procs(), key=lambda x: x.memory_info().rss); t0 = p.cpu_times(); w0 = time.time(); time.sleep(sec); t1 = p.cpu_times()
    return round(100 * ((t1.user + t1.system) - (t0.user + t0.system)) / (time.time() - w0)), round(p.memory_info().rss / 1e6)
def t_4k():
    for f in ["phim-a.mp4", "phim-4k.mp4"]:
        c, m = cpu(os.path.join(VID, f)); ok("tải CPU " + f, True, f"{c}% của một nhân, RAM {m} MB, máy {psutil.cpu_count()} nhân"); shot("cpu-" + f)
step("4K", t_4k)

def t_ai():
    s = settings(); s.update({"aiMode": "hear", "aiAsr": "sensevoice", "aiTarget": "vi", "aiTranslator": "hy-mt3", "aiGpuCard": "cpu", "aiAsrCard": "0", "aiDenoise": "0"})
    kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8")); start(A); time.sleep(4); click(.65, .4); key("alt", "i")
    for i in range(3): time.sleep(10); shot(f"phu-de-ai-{10 * (i + 1)}s")
    key("alt", "e"); time.sleep(4); shot("danh-sach-cau")
    pyautogui.click(850, 420); time.sleep(3); shot("bam-mot-cau"); key("tab"); time.sleep(1); shot("danh-sach-cau-rong")
    click(.4, .4); time.sleep(.6); key("home"); time.sleep(1.2); shot("home-ve-dau-cau"); key("end"); time.sleep(1.2); shot("end-cau-ke")
    key("r"); time.sleep(9); shot("lap-cau-9s"); key("r"); time.sleep(.5)
    key("backspace"); time.sleep(1)
    for i in range(3): time.sleep(20); shot(f"dich-{20 * (i + 1)}s")
    key("backspace"); time.sleep(50); shot("phu-de-ai-cuoi")
    pr = {q.info["name"]: q.nice() for q in psutil.process_iter(["name"]) if (q.info["name"] or "").lower() in ("javaw.exe", "java.exe", "llama-server.exe", "ffmpeg.exe", "playerm.exe")}
    ok("SubAI chạy ưu tiên thấp", any(k.lower().startswith("java") and v == psutil.BELOW_NORMAL_PRIORITY_CLASS for k, v in pr.items()), {k: str(v) for k, v in pr.items()})
    w = main_win(); win32gui.PostMessage(w[0], win32con.WM_CLOSE, 0, 0); time.sleep(8)
    for p in sorted(procs(), key=lambda x: -x.memory_info().rss)[:1]:  # chưa thoát: in luồng để biết cái gì giữ app (HANDOFF mục 44)
        jcmd = os.path.join(os.environ.get("JAVA_HOME_17_X64") or os.environ.get("JAVA_HOME", ""), "bin", "jcmd.exe")
        try: print(subprocess.run([jcmd, str(p.pid), "Thread.print"], capture_output=True, text=True, errors="replace", timeout=30).stdout, flush=True)
        except Exception as e: print("không in được luồng:", e, flush=True)
    left = [q.info["name"] for q in psutil.process_iter(["name"]) if (q.info["name"] or "").lower() in ("javaw.exe", "llama-server.exe", "playerm.exe")]
    ok("đóng app không sót tiến trình", not left, left)
    lines = []
    for f in os.listdir(os.path.join(DATA, "cache")): lines += json.load(open(os.path.join(DATA, "cache", f), encoding="utf-8")).get("lines", [])
    ok("có câu nghe được và câu dịch", any(l.get("vi") for l in lines), f"{len(lines)} câu, {sum(1 for l in lines if l.get('vi'))} đã dịch; vd. {[(l['t'], l.get('vi')) for l in lines[:3]]}")
if WITH_AI: step("phụ đề AI", t_ai)

def t_native():
    """Cách vẽ native ("VLC vẽ trực tiếp"): phụ đề AI phải hiện trên hình (câu đã có sẵn trong bộ nhớ đệm từ bước trên)."""
    s = settings(); s["render"] = "native"; kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8")); start(A); time.sleep(5); shot("native-phim")
    key("alt", "i")
    for i in range(5): time.sleep(6); shot(f"native-phu-de-{i + 1}")
    s = settings(); s["render"] = "direct"; kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))
if WITH_AI: step("VLC vẽ trực tiếp", t_native)

def resume_of(name):
    return next((v for k, v in settings().get("resume", {}).items() if name in k), None)

def close_app():
    w = main_win(); win32gui.PostMessage(w[0], win32con.WM_CLOSE, 0, 0); t = time.time()
    while procs() and time.time() - t < 15: time.sleep(.2)
    return round(time.time() - t, 1)

def t_chapter():
    """Chương, phím S, lặp A–B (HANDOFF mục 48)."""
    kill(); T = os.path.join(VID, "tap", "tap-1.mkv"); start(T); time.sleep(2); click(.65, .4)
    for _ in range(4): key("right")
    time.sleep(1.5); shot("chuong-mo-dau"); key("s"); time.sleep(1.5); shot("sau-bo-qua")
    key("["); time.sleep(3); key("]"); time.sleep(12); shot("lap-a-b"); t = close_app()
    r = resume_of("tap-1"); ok("S bỏ qua mở đầu, lặp A–B giữ trong đoạn", bool(r) and 49000 <= r <= 60000, f"chỗ dừng {r} ms"); ok("đóng app", t < 5, f"{t} giây")
    start(T); time.sleep(3); click(.65, .4, button="right"); time.sleep(1); shot("menu-chinh"); key("esc")
    for _ in range(5): key("ctrl", "right")
    time.sleep(1.5); shot("chuong-ket-thuc"); key("s"); time.sleep(5); ok("S ở đoạn kết: sang tập kế", "tap-2" in main_win()[1], main_win()[1]); shot("tap-ke")
    s = settings(); s["render"] = "native"; kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))
    start(T); time.sleep(2); click(.65, .4)
    for _ in range(3): key("right")
    time.sleep(1.5); shot("native-chuong"); s = settings(); s["render"] = "direct"; kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))
step("chương, lặp A–B", t_chapter)

def t_nano():
    s = settings(); s.update({"aiMode": "hear", "aiAsr": "cohere-nano", "aiTarget": "vi", "aiTranslator": "hy-mt3", "aiGpuCard": "cpu", "aiAsrCard": "0", "aiDenoise": "0"})
    s.pop("resume", None); kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8")); start(A); time.sleep(3); click(.65, .4); key("alt", "i"); time.sleep(1); key("alt", "e")
    for i in range(3): time.sleep(20); shot(f"nano-{20 * (i + 1)}s")
    key("alt", "h"); time.sleep(2.5); shot("nano-bat-cc"); key("alt", "h"); time.sleep(1.5); shot("nano-tat-cc")
    t = close_app(); ok("đóng app lúc Nano đang nghe", t < 9, f"{t} giây"); time.sleep(2); got = []
    for f in os.listdir(os.path.join(DATA, "cache")):
        j = json.load(open(os.path.join(DATA, "cache", f), encoding="utf-8"))
        if j.get("asr") == "cohere-nano": got += j.get("lines", [])
    ok("Cohere Nano nghe được trên Windows", len(got) > 5, f"{len(got)} câu; vd. {[(l['t'], l.get('vi')) for l in got[:4]]}")
if WITH_AI: step("Cohere Nano", t_nano)

def t_web():
    """Link YouTube thật. Máy của GitHub hay bị YouTube chặn, nên chỉ ghi lại kết quả, không tính là hỏng."""
    import pyperclip
    exe = os.path.join(DATA, "models", "ytdlp", "yt-dlp.exe"); U = "https://www.youtube.com/watch?v=jNQXAC9IVRw"
    r = subprocess.run([exe, "-J", "--no-playlist", U], capture_output=True, text=True, errors="replace", timeout=120)
    try:
        j = json.loads(r.stdout); print("  yt-dlp:", j.get("extractor_key"), "phụ đề", list((j.get("subtitles") or {}))[:20], "máy nghe", [k for k in (j.get("automatic_captions") or {}) if k.endswith("-orig") or k == "vi"], "dạng", [x.get("ext") for x in next(iter((j.get("subtitles") or {}).values()), [])])
    except Exception: print("  yt-dlp không lấy được:", r.stderr[-300:]); return
    kill(); start(A); click(.65, .4); pyperclip.copy(U); key("ctrl", "v"); time.sleep(20); shot("youtube"); ok("mở link YouTube", True, main_win()[1])
    click(.65, .4, button="right"); time.sleep(1); shot("youtube-menu"); key("esc")
    key("ctrl", "k"); time.sleep(.8); pyperclip.copy("Phụ đề của trang web"); key("ctrl", "v"); time.sleep(.8); shot("youtube-tim-phu-de"); key("enter"); time.sleep(6); shot("youtube-phu-de")
    d = os.path.join(DATA, "websubs"); print("  tệp phụ đề:", os.listdir(d) if os.path.isdir(d) else "không có")
if WITH_AI: step("YouTube", t_web)

def t_wait():
    """Dừng chờ phụ đề lúc mở phim (HANDOFF mục 52): bật AI ở phim B, mở phim A thì phải dừng rồi tự chạy tiếp."""
    shutil.rmtree(os.path.join(DATA, "cache"), ignore_errors=True)
    s = settings(); s.update({"aiMode": "hear", "aiAsr": "sensevoice", "aiTarget": "", "aiAsrCard": "0", "aiDenoise": "0", "aiWait": "1"}); s.pop("resume", None)
    kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8")); start(B); time.sleep(2); click(.65, .4); key("alt", "i"); time.sleep(12)
    # đổi qua lại giữa các phim: phim trước đang chạy là lúc dễ dừng nhầm phim cũ; mỗi lượt xoá bộ nhớ đệm để phải nghe lại
    for i, f in enumerate([A, B, A, B, A]):
        shutil.rmtree(os.path.join(DATA, "cache"), ignore_errors=True)
        n = os.path.basename(f)[:6]; subprocess.Popen([EXE, f], cwd=APP); t0 = time.time(); wait(lambda: main_win() and n in main_win()[1], 15); seen = []
        # đo dày 0,25 giây (cú dừng có khi chưa tới một giây); ghi từng quãng [bắt đầu, chạy hay đứng, dài bao lâu]
        last = region().tobytes(); runs = []; shots = 0
        while time.time() - t0 < 16:
            time.sleep(.22); c = region().tobytes(); mv = sum(abs(x - y) for x, y in zip(last, c)) / 3200 > .1; last = c; now = round(time.time() - t0, 1)
            if not runs or runs[-1][1] != mv: runs.append([now, mv, 0])
            runs[-1][2] = round(now - runs[-1][0], 1)
            if not mv and runs[-1][2] >= .4 and shots < sum(1 for r in runs if not r[1]): shots = sum(1 for r in runs if not r[1]); shot(f"cho-luc-mo-phim-{i + 1}-{shots}")
        stops = [r for r in runs if not r[1] and r[2] >= .4]
        ok(f"mở phim thì dừng chờ phụ đề rồi tự chạy, lượt {i + 1}", len(stops) == 1 and runs[-1][1], runs)
    s = settings(); s["aiWait"] = "0"; kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))
if WITH_AI: step("chờ lúc mở phim", t_wait)

def t_subcat():
    """SubtitleCat thật: tìm, chọn bản đầu, dùng. Trang web có thể chặn máy GitHub nên chỉ ghi lại."""
    import pyperclip
    f = os.path.join(VID, "rieng", "Interstellar.2014.1080p.mp4"); shutil.copy(B, f); kill(); start(f); click(.65, .4)
    key("ctrl", "k"); time.sleep(.8); pyperclip.copy("Tìm phụ đề trên mạng"); key("ctrl", "v"); time.sleep(.6); key("enter"); w = wait(lambda: wins("Tìm phụ đề"), 6); time.sleep(8); shot("subcat-ket-qua")
    ok("hộp Tìm phụ đề mở", bool(w)); h, _, l, t, r, b = w[0]
    pyautogui.click((l + r) // 2, t + 190); time.sleep(6); shot("subcat-tieng"); pyautogui.click(r - 58, t + 232); time.sleep(8); shot("subcat-dung")
    d = os.path.join(DATA, "subs"); fs = os.listdir(d) if os.path.isdir(d) else []; ok("tải được phụ đề từ SubtitleCat", bool(fs) and not wins("Tìm phụ đề"), fs)
step("SubtitleCat", t_subcat)

def t_formats():
    """Nhiều dạng phim ở cả hai cách vẽ: hình phải chạy (HANDOFF mục 50)."""
    d = os.path.join(VID, "dang")
    for r in ("direct", "native"):
        s = settings(); s["render"] = r; s.pop("resume", None); kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))
        for f in sorted(os.listdir(d)):
            kill(); start(os.path.join(d, f)); m = moving(); shot(f"dang-{r}-{f}"); ok(f"phát được {f} ({r})", m[0], m[1])
            if f.endswith("ass.mkv"): click(.65, .4); key("alt", "l"); time.sleep(2.5); shot(f"phu-de-trong-phim-{r}")
    s = settings(); s["render"] = "direct"; kill(); json.dump(s, open(os.path.join(DATA, "settings.json"), "w", encoding="utf-8"))
step("nhiều dạng phim", t_formats)

def t_portable():
    kill(); d = os.path.join(APP, "data"); os.makedirs(d, exist_ok=True); open(os.path.join(d, "import-from.txt"), "w").write(DATA)
    start(A); time.sleep(3); ok("portable: chép cài đặt và phát được", os.path.isfile(os.path.join(d, "settings.json")) and not os.path.exists(os.path.join(d, "import-from.txt")) and "phim-a" in main_win()[1], os.listdir(d)); shot("portable")
step("portable", t_portable)
kill()
for f in ("subai.log", "llama-server.log"):
    for base in (DATA, os.path.join(APP, "data")):
        p = os.path.join(base, f)
        if os.path.isfile(p): shutil.copy(p, os.path.join(OUT, f if base == DATA else "portable-" + f))
bad = [r for r in results if not r[1]]
open(os.path.join(OUT, "ket-qua.txt"), "w", encoding="utf-8").write("\n".join(("ĐẠT  " if g else "HỎNG ") + a + "  · " + str(c) for a, g, c in results))
print(f"\n{len(results) - len(bad)}/{len(results)} đạt")
