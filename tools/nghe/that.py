"""So Silero với WhisperSeg, rồi nối CrispASR, bằng mô hình thật qua SubAI (chạy trên Windows, .github/workflows/test-nghe.yml)."""
import asyncio, difflib, glob, json, os, re, subprocess, sys, time, urllib.request
import numpy as np
from scipy.signal import lfilter, butter
app, ca = os.path.abspath(sys.argv[1]), os.path.abspath(sys.argv[2]); os.makedirs("kq", exist_ok=True); SR = 16000
L = ["おはようございます。", "今夜、船が港に着きます。", "あなたの弟に本当のことを言ってください。", "こんなに美しい場所は見たことがありません。", "去年の夏に何があったか覚えていますか。", "お金がどこにあるか誰も知りません。",
     "ドアを閉めて座ってください。", "彼女は明日戻ってくると言いました。", "天気が悪くなってきたので、早く帰りましょう。", "手伝ってくれて、ありがとうございます。", "駅までの道を教えてください。", "この魚はとても美味しいです。",
     "静かにしてください。", "また来週会いましょう。", "ちょっと待って。", "どうしたの。"]
r = np.random.default_rng(3)

def voice(i, s, v):
    import edge_tts
    f = f"kq/{v[6:12]}{i}.mp3"
    for k in range(4):
        try: asyncio.run(edge_tts.Communicate(s, v).save(f)); break
        except Exception as e: print("TTS thử lại", e); time.sleep(3)
    raw = subprocess.run(["ff/ffmpeg", "-v", "error", "-i", f, "-ar", str(SR), "-ac", "1", "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, "<f4").astype(float); on = np.where(abs(x) > .01)[0]; return x[on[0]:on[-1]] / abs(x).max() * .5

def whisper(x, p=18, n=400):
    """Bỏ thanh quản: giữ hình miệng (LPC), thay nguồn bằng tiếng hơi."""
    w = np.hanning(n); y = np.zeros(len(x) + n)
    for a in range(0, len(x) - n, n // 2):
        f = x[a:a + n] * w; c = np.correlate(f, f, "full")[n - 1:n + p]
        if c[0] < 1e-6: continue
        R = c[abs(np.subtract.outer(np.arange(p), np.arange(p)))] + np.eye(p) * c[0] * 1e-4; q = np.linalg.solve(R, c[1:])
        e = lfilter([1], np.r_[1, -q], r.normal(0, 1, n)); y[a:a + n] += e * w * np.sqrt((f ** 2).mean() / max((e ** 2).mean(), 1e-12)) * 1.6
    b, a = butter(2, 300 / (SR / 2), "high"); return lfilter(b, a, y[:len(x)])

def db(x, d): return x * 10 ** (d / 20)
kinds = [("bình thường", lambda x: x, 1.4), ("nhỏ (-26 dB)", lambda x: db(x, -26), 1.4), ("thì thầm (-8 dB)", lambda x: db(whisper(x), -8), 1.4), ("thì thầm nhỏ (-22 dB)", lambda x: db(whisper(x), -22), 1.4), ("nói sát nhau 0,4 giây", lambda x: x, .4), ("nhỏ, sát nhau 0,6 giây", lambda x: db(x, -26), .6), ("có nhạc nền", lambda x: x, 1.0)]
base = [voice(i, s, "ja-JP-NanamiNeural" if i % 2 else "ja-JP-KeitaNeural") for i, s in enumerate(L)]
out, tl, t = [np.zeros(SR)], [], 1.0
for k, f, g in kinds:
    for i, x in enumerate(base):
        y = f(x); out += [y, np.zeros(int(SR * g))]; tl.append((k, t, t + len(y) / SR, L[i])); t += len(y) / SR + g
# nhạc nền dưới kiểu cuối, thấp hơn lời khoảng 12 dB
z0 = [z for z in tl if z[0] == "có nhạc nền"][0][1]; bed = np.arange(int((t - z0) * SR)) / SR; bed = sum(np.sin(2 * np.pi * h * bed * (1 + .0 * h)) for h in (196, 247, 294, 392, 587)) * (.6 + .4 * np.sin(2 * np.pi * bed / .5)) * .012
# 60 giây không lời: nhạc hợp âm rồi tiếng thở, để đếm chữ rác
n = SR * 60; tt = np.arange(n) / SR; m = np.zeros(n)
for j in range(30):
    a, b = j * SR * 2, (j + 1) * SR * 2; q = [220, 277, 330, 440] if j % 2 else [196, 247, 294, 392]
    m[a:b] = sum(np.sin(2 * np.pi * h * tt[a:b]) for h in q) * np.exp(-(tt[a:b] - tt[a]) * 1.2) * .06
m[SR * 30:] = lfilter(*butter(2, [400 / 8000, 2500 / 8000], "band"), r.normal(0, .12, n))[SR * 30:] * np.clip(np.sin(2 * np.pi * tt[SR * 30:] / 2.6), 0, 1)
music = (t, t + 60); out += [m, np.zeros(SR)]
x = np.concatenate(out); q0 = int(z0 * SR); x[q0:q0 + len(bed)] += bed[:len(x) - q0]; x += r.normal(0, 10 ** (-58 / 20), len(x)); (np.clip(x, -1, 1) * 32767).astype("<i2").tofile("kq/ja.raw"); dur = len(x) / SR
subprocess.run(["ff/ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "kq/ja.raw", "-f", "lavfi", "-i", "color=c=blue:s=320x180:r=10", "-shortest", "-c:v", "mpeg4", "-c:a", "aac", "-b:a", "128k", "kq/film.mp4"], check=True)
print(f"phim thử {dur:.0f} giây, {len(tl)} câu", flush=True)

data = os.path.abspath("data"); sub = os.path.join(app, "app", "resources", "subai"); env = dict(os.environ); env["PATH"] = os.path.join(sub, "sherpa") + ";" + env["PATH"]
p = subprocess.Popen([os.path.join(app, "runtime", "bin", "java.exe"), "-cp", os.path.join(app, "app", "*"), "app.playerm.subai.Server", "--data", data, "--home", sub, "--watch-stdin"],
                     stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=open("kq/err.txt", "w"), text=True, env=env)
_, port, tok = p.stdout.readline().split()
def call(path, body=None):
    q = urllib.request.Request(f"http://127.0.0.1:{port}{path}", json.dumps(body).encode() if body is not None else None, {"X-SubAI-Token": tok, "Content-Type": "application/json"}); return json.load(urllib.request.urlopen(q, timeout=120))
want = ["silero-vad", "haas-ja", "whisperseg"]
for i in want: call("/models/download", {"id": i})
end = time.time() + 600
while time.time() < end:
    ps = {q["id"]: q for q in call("/models")["packs"]}; left = [i for i in want if not ps[i].get("ready")]; err = {i: ps[i].get("error") for i in left if ps[i].get("error")}
    if not left or err: break
    time.sleep(3)
print("tải mô hình: còn", left, err, flush=True)

clean = lambda s: re.sub(r"[\W_]+", "", s)
def run(name, asr, soft):
    import shutil; shutil.rmtree(os.path.join(data, "cache"), ignore_errors=True)
    i = call("/session", {"mode": "hear", "url": os.path.abspath("kq/film.mp4"), "key": "f", "title": "f", "position": 0, "asr": asr, "target": "", "denoise": False, "softVoice": soft, "localFile": True})["id"]; t0 = time.time(); first = None
    while time.time() - t0 < 500:
        q = call(f"/session/cues?id={i}&pos=0&from=0&to=9999999&playing=0"); st = q["status"]
        if q["cues"] and first is None: first = round(time.time() - t0, 1)
        if st["error"]: print("LỖI", st["error"]); break
        m = re.search(r"đã nghe (\d+):(\d+)", st["text"])
        if m and int(m[1]) * 60 + int(m[2]) >= dur - 4: break
        time.sleep(.5)
    took = time.time() - t0; time.sleep(1); a = call(f"/session/all?id={i}")["cues"]; note = q.get("note"); call("/session/close", {"id": i}); time.sleep(1)
    print(f"\n== {name}: {took:.0f} giây cho {dur:.0f} giây phim, câu đầu sau {first} giây, {len(a)} câu · {st['text']} {note or ''}")
    for k, _, _ in kinds:
        g = [z for z in tl if z[0] == k]; hit = 0; sim = 0; off = []
        for _, b, e, s in g:
            h = "".join(c["t"] for c in a if min(c["e"], e * 1000) - max(c["s"], b * 1000) > 150); hit += bool(h); sim += difflib.SequenceMatcher(None, clean(s), clean(h)).ratio()
        for _, b, e, s in g:
            v = [c["s"] / 1000 - b for c in a if min(c["e"], e * 1000) - max(c["s"], b * 1000) > 150]
            if v: off.append(v[0])
        print(f"   {k:22s} giờ hiện lệch giữa {np.median(off) if off else 0:+.2f}, xa nhất {max(off, key=abs) if off else 0:+.2f} giây · có chữ {hit}/{len(g)} · giống lời gốc {sim / len(g) * 100:.0f}%")
    junk = [c["t"] for c in a if c["s"] >= music[0] * 1000 - 200]; print(f"   60 giây không lời: {len(junk)} câu rác {junk[:12]}", flush=True)
    if "Haas-ja" in name:
        for z in a: print(f"     {z['s'] / 1000:7.2f}-{z['e'] / 1000:7.2f} {z['t']}", flush=True)
    json.dump(a, open(f"kq/{re.sub(r'[^A-Za-z0-9]+', '-', name)}.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
def probe():
    """Số thô của WhisperSeg quanh từng câu thật: vào sớm/muộn, ra sớm/muộn bao nhiêu ms, chỗ lặng giữa hai câu xuống tới đâu."""
    import onnxruntime as ort
    from transformers import WhisperFeatureExtractor
    y = np.fromfile("kq/ja.raw", "<i2").astype("f4") / 32768; fe = WhisperFeatureExtractor(feature_size=80); se = ort.InferenceSession(os.path.join(data, "models", "whisperseg", "whisperseg.onnx"))
    print("vào", [(v.name, v.shape) for v in se.get_inputs()], "ra", [(v.name, v.shape) for v in se.get_outputs()])
    P = np.full(len(y) // 320 + 1600, np.nan); t0 = time.time(); n = 0
    for a in range(0, len(y), SR * 25):
        o = se.run(None, {se.get_inputs()[0].name: fe(y[a:a + SR * 30], sampling_rate=SR, return_tensors="np").input_features})[0][0]; n += 1; o = 1 / (1 + np.exp(-o))
        f = a // 320; k = 0 if a == 0 else 125; P[f + k:f + 1500] = o[k:]
    print(f"{(time.time() - t0) / n * 1000:.0f} ms một cửa sổ (python)")
    np.set_printoptions(precision=2, suppress=True, linewidth=250)
    for j, (k, b, e, s) in enumerate(tl):
        fb, fe_ = int(b * 50), int(e * 50); nx = int(tl[j + 1][1] * 50) if j + 1 < len(tl) else fe_ + 60; on = [i for i in range(max(0, fb - 40), nx) if P[i] >= .35]; gap = P[fe_:nx]
        print(f"  {k[:10]:10s} vào {((on[0] if on else 0) - fb) * 20:+5d} ms · ra {(max([i for i in on if i < fe_ + 65], default=0) - fe_) * 20:+5d} ms · đáy chỗ lặng {gap.min():.2f} · dưới 0,2: {(gap < .2).sum() * 20} ms · dưới 0,35: {(gap < .35).sum() * 20} ms · trong câu thấp nhất {P[fb + 5:fe_ - 5].min():.2f}")
    m = P[int(music[0] * 50):int(music[1] * 50)]; print("không lời: cao nhất", round(float(np.nanmax(m)), 2), flush=True)

if not left:
    run("Haas-ja Silero", "haas-ja", False); run("Haas-ja WhisperSeg", "haas-ja", True)

exe = glob.glob(os.path.join(ca, "cpu", "**", "crispasr.exe"), recursive=True)[0]
c = subprocess.Popen([exe, "--server", "-m", os.path.join(ca, "haas-ja-v1.0-q8_0.gguf"), "--port", "8090", "-l", "ja"], cwd=os.path.dirname(exe), stdout=open("kq/crispasr.log", "w"), stderr=subprocess.STDOUT)
for _ in range(90):
    try: print("\nCrispASR /v1/models:", urllib.request.urlopen("http://127.0.0.1:8090/v1/models", timeout=3).read().decode()[:400]); break
    except Exception as e: last = e; time.sleep(1)
else: print("CrispASR không trả lời:", last, "mã thoát", c.poll())
conn = {"id": "c1", "title": "CrispASR Haas", "kind": "asr", "baseUrl": "http://127.0.0.1:8090", "model": "haas"}
try:
    print("Thử kết nối:", call("/connections/test", {"conn": conn})); call("/connections", {"list": [conn]}); run("CrispASR WhisperSeg", "conn:c1", True)
except Exception as e: print("LỖI CrispASR", e)
c.kill(); time.sleep(1); print("\n--- crispasr.log"); print("\n".join(open("kq/crispasr.log", encoding="utf-8", errors="replace").read().splitlines()[:40]))
p.stdin.close(); p.wait(20); print("\n--- SubAI"); print("\n".join(z for z in open("kq/err.txt", encoding="utf-8", errors="replace").read().splitlines() if " W " in z or "whisperseg" in z.lower())[:3000])
for f in glob.glob("kq/*.mp3") + ["kq/ja.raw"]: os.remove(f)
