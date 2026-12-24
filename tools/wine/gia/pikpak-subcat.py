import http.server,re,json,urllib.parse as U
B="http://127.0.0.1:8097"; restored=[]
def vid(i,n,d=180): return dict(id=i,name=n,kind="drive#file",mime_type="video/mp4",file_category="VIDEO",size="1000",modified_time="2026-12-20T10:00:00.000+08:00",params={"duration":str(d)},medias=[dict(is_origin=True,video=dict(height=720,duration=d),link=dict(url=B+"/v.mp4?"+i))],links={"application/octet-stream":{"url":B+"/v.mp4?"+i}},web_content_link=B+"/v.mp4?"+i)
def fold(i,n): return dict(id=i,name=n,kind="drive#folder",size="0")
T={"VOmuaphim01":{"":[fold("f1","Mùa 1")],"f1":[vid("t1","Tap 1.mp4",600),vid("t2","Tap 2.mp4")]},"VOmatkhau02":{"":[vid("m1","Phim co mat khau.mp4")]}}
ALL={v["id"]:v for s in T.values() for l in s.values() for v in l}
srt="".join(f"{i+1}\n00:{i*3//60:02d}:{i*3%60:02d},000 --> 00:{(i*3+2)//60:02d}:{(i*3+2)%60:02d},900\nWeb line {i}\n\n" for i in range(60))
class H(http.server.BaseHTTPRequestHandler):
    def log_message(s,*a): pass
    def js(s,o): s.b(json.dumps(o).encode(),"application/json")
    def b(s,b,ct="text/html",code=200,extra={}):
        s.send_response(code); s.send_header("Content-Type",ct); s.send_header("Content-Length",str(len(b)))
        for k,v in extra.items(): s.send_header(k,v)
        s.end_headers()
        try: s.wfile.write(b)
        except Exception: pass
    def do_POST(s):
        d=json.loads(s.rfile.read(int(s.headers["Content-Length"] or 0)) or "{}"); print("POST",s.path[:60],d,flush=True)
        if "share/restore" in s.path: restored.append(d["file_ids"][0]); return s.js({"file_id":"moi-"+d["file_ids"][0]})
        s.js({"captcha_token":"c","expires_in":300})
    def do_GET(s):
        u=U.urlparse(s.path); q={k:v[0] for k,v in U.parse_qs(u.query).items()}; p=u.path
        if p=="/v.mp4":
            print("PHÁT",u.query,flush=True); d=open("/tmp/yt/www/v.mp4","rb").read(); m=re.match(r"bytes=(\d+)-(\d*)",s.headers.get("Range") or ""); a=int(m[1]) if m else 0; e=int(m[2]) if m and m[2] else len(d)-1
            return s.b(d[a:e+1],"video/mp4",206 if m else 200,{"Accept-Ranges":"bytes",**({"Content-Range":f"bytes {a}-{e}/{len(d)}"} if m else {})})
        if p=="/drive/v1/share/detail":
            sh=T.get(q["share_id"]); print("SHARE",q["share_id"],q.get("parent_id"),flush=True)
            if not sh: return s.js({"share_status":"NOT_FOUND","share_status_text":"Link đã hết hạn"})
            if "matkhau" in q["share_id"] and q.get("pass_code_token")!="ptok": return s.js({"share_status":"PASS_CODE_EMPTY"})
            return s.js({"share_status":"OK","files":sh.get(q.get("parent_id",""),[])})
        if p=="/drive/v1/share": return s.js({"pass_code_token":"ptok"} if q.get("pass_code")=="abcd" else {})
        if p=="/drive/v1/share/file_info": return s.js({"file_info":ALL[q["file_id"]]})
        if p=="/drive/v1/files": return s.js({"files":[vid("cua-toi","Phim cua toi.mp4")]})
        if p.startswith("/drive/v1/files/"):
            i=p.split("/")[-1]; v=dict(ALL.get(i.replace("moi-",""),vid(i,"Phim cua toi.mp4")),id=i); return s.js(v)
        if p=="/index.php": print("TÌM",q,flush=True); return s.b('<table><tr><td><a href="subs/1/Film.2014 [A].html">Film 2014 [A]</a> (translated from English)</td><td>23 downloads</td><td>3 languages</td></tr><tr><td><a href="subs/2/Khac.html">Film khác</a></td><td>5 downloads</td><td>2 languages</td></tr></table>'.encode())
        if p.endswith(".html"): return s.b(b'<a href="/subs/1/f-en.srt">x</a><a href="/subs/1/f-vi.srt">x</a><a href="/subs/1/f-ja.srt">x</a>')
        if p.endswith(".srt"): return s.b(srt.encode(),"text/plain")
        s.b(b"",code=404)
http.server.ThreadingHTTPServer(("127.0.0.1",8097),H).serve_forever()
