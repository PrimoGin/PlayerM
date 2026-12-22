import subprocess as S,time,os,json,sys
sys.path.insert(0,'/tmp'); import ui; from ui import sh,click,move,key,shot,sheet
D='/tmp/wp/drive_c/users/root/AppData/Local/PlayerM'; H=None
def helper():
    for f in ('cmd','out'):
        if os.path.exists('/tmp/wh/'+f): os.remove('/tmp/wh/'+f)
    cp='Z:\\tmp\\wh;'+';'.join('Z:'+f'/tmp/b30/PlayerM/app/{f}'.replace('/','\\') for f in os.listdir('/tmp/b30/PlayerM/app') if f.startswith('jna'))
    S.Popen(['/tmp/w.sh','wine','explorer','/desktop=pm,1280x900','Z:\\tmp\\b30\\PlayerM\\runtime\\bin\\javaw.exe','-cp',cp,'W'],stdin=S.DEVNULL,stdout=open('/tmp/wh/log','w'),stderr=S.STDOUT)
    for i in range(60):
        if os.path.exists('/tmp/wh/out'): return
        time.sleep(.3)
    print('không mở được phần đọc cửa sổ')
def rd(): time.sleep(.4); return open('/tmp/wh/out',encoding='utf-8').read().split('\n')
def stack(): return rd()[1].split('|')
def fg(): return rd()[0]
def act(t): open('/tmp/wh/cmd','w',encoding='utf-8').write('act '+t); time.sleep(1)
def start(app,film='Z:\\tmp\\vid\\phim-a.mp4',wait=18,**k):
    sh('/tmp/w.sh wineserver -k'); time.sleep(1.5); s={"folders":["Z:\\tmp\\vid"],"volume":20,"repeat":"one","hwDecode":"0"}; s.update(k); json.dump(s,open(D+'/settings.json','w'))
    S.Popen(f"cd {app}; /tmp/w.sh wine explorer /desktop=pm,1280x900 PlayerM.exe '{film}' > /tmp/pm.log 2>&1",shell=True); time.sleep(wait); helper()
def notepad(): 
    if any('Notepad' in x for x in stack()): act([x for x in stack() if 'Notepad' in x][0])
    else: S.Popen(['/tmp/w.sh','wine','explorer','/desktop=pm,1280x900','notepad.exe'],stdout=S.DEVNULL,stderr=S.DEVNULL); time.sleep(3)
def moving(x=950,y=150): 
    c=f'import -window root -crop 200x450+{x}+{y} rgb:- | md5sum'; a=sh(c); time.sleep(.7); return a!=sh(c)
def space(): a=moving(); key('space',1); b=moving(); key('space',1); return a!=b
def ck(n,g,x=''): print('ĐẠT ' if g else 'HỎNG',n,x,flush=True)
