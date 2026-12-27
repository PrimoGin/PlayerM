# Thử cả luồng nghe của SubAI trên Linux (HANDOFF mục 54c): gia.py tạo bộ dò giả, wav.py tạo phim tiếng Nhật (cần pyopenjtalk-plus), rồi chạy tệp này.
import json,subprocess,sys,time,urllib.request,glob,os,shutil,threading,http.server,re
CP="/tmp/full/j:/home/claude/playerm/src/main/resources:"+":".join(x for x in glob.glob("/tmp/b30/PlayerM/app/*.jar") if "/PlayerM-0" not in x)
L=os.path.realpath("home/sherpa"); env=dict(os.environ,LD_LIBRARY_PATH=L); env.pop("JAVA_TOOL_OPTIONS",None)
class H(http.server.BaseHTTPRequestHandler):
    n=0
    def log_message(s,*a): pass
    def out(s,o): b=json.dumps(o).encode(); s.send_response(200); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_GET(s): s.out({"data":[{"id":"haas"}]})
    def do_POST(s):
        b=s.rfile.read(int(s.headers["Content-Length"])); H.n+=1; H.last=(s.path,len(b)); s.out({"text":f"これは{H.n}番目の文です。"})
threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1",8099),H).serve_forever,daemon=True).start()
p=subprocess.Popen(["java","-Dsherpa_onnx.native.path="+L,"-cp",CP,"app.playerm.subai.Server","--data",os.path.abspath("data"),"--home",os.path.abspath("home"),"--watch-stdin"],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=open("err.txt","w"),text=True,env=env)
_,port,tok=p.stdout.readline().split()
def call(path,body=None):
    r=urllib.request.Request(f"http://127.0.0.1:{port}{path}",json.dumps(body).encode() if body is not None else None,{"X-SubAI-Token":tok,"Content-Type":"application/json"}); return json.load(urllib.request.urlopen(r,timeout=120))
print({q["id"]:q["ready"] for q in call("/models")["packs"] if q["ready"]}); tl=json.load(open("tl.json"))
call("/connections",{"list":[{"id":"c1","title":"CrispASR","kind":"asr","baseUrl":"http://127.0.0.1:8099","model":"haas"}]})
def run(name,asr,soft,seek=None,clear=True,pos=0,recut=False):
    if clear: shutil.rmtree("data/cache",ignore_errors=True)
    s=call("/session",{"mode":"hear","url":os.path.abspath("film.mp4"),"key":"f","title":"f","position":pos,"asr":asr,"target":"","denoise":False,"softVoice":soft,"recut":recut,"localFile":True}); i=s["id"]; t0=time.time(); first=None; sk=seek; hist=[]
    while time.time()-t0<150:
        r=call(f"/session/cues?id={i}&pos={pos}&from=0&to=999999&playing=0"+("&seek=1" if sk and time.time()-t0>sk[0] else ""))
        if sk and time.time()-t0>sk[0]: pos=sk[1]; sk=None
        st=r["status"]; n=len(r["cues"])
        if n and first is None: first=round(time.time()-t0,1)
        if not hist or hist[-1]!=st["text"]: hist.append(st["text"])
        if st["error"]: print("LỖI",st["error"]); break
        if 'đã nghe 2:19' in st['text'] and time.time()-t0>6 : break
        time.sleep(.3)
    a=call(f"/session/all?id={i}")["cues"]; call("/session/close",{"id":i}); time.sleep(1)
    ok=sum(any(c["s"]<e*1000 and c["e"]>b*1000 for c in a) for b,e,_ in tl)
    off=[0] if not a else [abs(min((c["s"]-b*1000 for c in a),key=abs)) for b,e,_ in tl]
    dup=sum(1 for x,y in zip(a,a[1:]) if y["s"]<x["e"]-50)
    print(f"\n== {name}: {time.time()-t0:.0f} giây, câu đầu sau {first}, {len(a)} câu, trúng {ok}/{len(tl)}, chồng {dup}, giờ lệch nhiều nhất {max(off):.0f} ms\n   {hist[-1]}"); print("   ",[c["t"] for c in a][14:24])
W=sys.argv[1:]
run("haas tay, WhisperSeg","haas-ja",True)
run("haas tay, tắt lại -> nghe lại bằng Silero","haas-ja",False,clear=False,recut=True)
run("mở lại, bật sẵn, không gạt: giữ nguyên","haas-ja",True,clear=False)
run("gạt bật","haas-ja",True,clear=False,recut=True)
run("Tự chọn, WhisperSeg","auto",True)
run("tua giữa chừng","haas-ja",True,seek=(1.0,90000))
run("máy chủ ngoài, WhisperSeg","conn:c1",True)
print(H.last)
p.stdin.close(); p.wait(20)
