# biên dịch rồi ghép vào bản build-30 thành /tmp/new/PlayerM để chạy thử bằng Wine
set -e; R=/home/claude/playerm; bash /tmp/fullc.sh $R /tmp/full/k 60; [ -f /tmp/full/k/app/playerm/MainKt.class ]
CP=$(ls /tmp/b30/PlayerM/app/*.jar | grep -v "/PlayerM-0" | tr '\n' ':'); rm -rf /tmp/full/j; mkdir -p /tmp/full/j
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS javac -nowarn --release 17 -encoding UTF-8 -d /tmp/full/j -cp "/tmp/full/k:$CP" -sourcepath /home/claude/ext/sherpa204/sherpa-onnx/java-api/src/main/java:$R/src/main/java $(find $R/src/main/java -name '*.java') 2>&1 | grep -v "^Note" || true
[ -d /tmp/new/PlayerM ] || { mkdir -p /tmp/new; cp -r /tmp/b30/PlayerM /tmp/new/; }
J=$(ls /tmp/b30/PlayerM/app/PlayerM-0*.jar); cp $J /tmp/new/PlayerM/app/; J=/tmp/new/PlayerM/app/$(basename $J); python3 - $J <<'P'
import sys,zipfile,os,shutil
j=sys.argv[1]; new={}
for d in ('/tmp/full/k','/tmp/full/j'):
    for r,_,fs in os.walk(d):
        for f in fs: p=os.path.join(r,f); new[os.path.relpath(p,d)]=p
R='/home/claude/playerm/src/main/resources'
for r,_,fs in os.walk(R):
    for f in fs: p=os.path.join(r,f); new[os.path.relpath(p,R)]=p
z=zipfile.ZipFile(j); o=zipfile.ZipFile(j+'.n','w',zipfile.ZIP_DEFLATED)
for i in z.infolist():
    if i.filename.startswith('app/playerm/') and i.filename.endswith('.class'): continue
    if i.filename in new: continue
    o.writestr(i,z.read(i))
for k,p in new.items(): o.write(p,k)
o.close(); shutil.move(j+'.n',j); print('ghép xong',len(new))
P
