"""Tải mô hình bằng chính SubAI trong bản dựng (thử luôn phần tải), để ở thư mục mô hình mặc định."""
import json, os, subprocess, sys, time, urllib.request
app = os.path.abspath(sys.argv[1]); data = os.path.join(os.environ["LOCALAPPDATA"], "PlayerM"); os.makedirs(data, exist_ok=True)
env = dict(os.environ); env["PATH"] = os.path.join(app, "app", "resources", "subai", "sherpa") + ";" + env["PATH"]
p = subprocess.Popen([os.path.join(app, "runtime", "bin", "java.exe"), "-cp", os.path.join(app, "app", "*"), "app.playerm.subai.Server", "--data", data,
                      "--home", os.path.join(app, "app", "resources", "subai"), "--watch-stdin"], stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, env=env)
_, port, tok = p.stdout.readline().split()
def call(path, body=None):
    r = urllib.request.Request(f"http://127.0.0.1:{port}{path}", json.dumps(body).encode() if body is not None else None, {"X-SubAI-Token": tok, "Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(r, timeout=120))
for i in sys.argv[2:]: call("/models/download", {"id": i})
end = time.time() + 900
while time.time() < end:
    ps = {q["id"]: q for q in call("/models")["packs"]}
    left = [i for i in sys.argv[2:] if not ps[i].get("ready")]
    err = {i: ps[i].get("error") for i in left if ps[i].get("error")}
    print("còn", left, err, flush=True)
    if not left or err: break
    time.sleep(8)
p.stdin.close(); p.wait(30)
sys.exit(1 if left else 0)
