import subprocess as S,time,os,sys
os.environ['DISPLAY']=':77'
def sh(c): return S.run(c,shell=True,capture_output=True,text=True).stdout.strip()
def click(x,y,b=1): sh(f'xdotool mousemove {x} {y}'); time.sleep(.15); sh(f'xdotool click {b}'); time.sleep(.5)
def move(x,y): sh(f'xdotool mousemove {x} {y}'); time.sleep(.3)
def key(k,w=.6): sh(f'xdotool key --clearmodifiers {k}'); time.sleep(w)
def shot(n): sh(f'import -window root /tmp/s/{n}.png'); return f'/tmp/s/{n}.png'
def wins(): return [l.split(None,3) for l in sh('wmctrl -l').splitlines()]
def stack(): # dưới -> trên, tên cửa sổ
    ids=sh("xprop -root _NET_CLIENT_LIST_STACKING").split('#')[-1].split(','); return [sh(f"xdotool getwindowname {i.strip()}") for i in ids]
def active(): return sh('xdotool getactivewindow getwindowname')
def other():
    """sang chương trình khác: một xterm nhỏ ở góc trên phải"""
    if not sh('pgrep -f "[x]term -T CLAUDE"'): S.Popen('xterm -T CLAUDE -geometry 40x8+950+0',shell=True); time.sleep(1.5)
    else: sh('wmctrl -a CLAUDE'); time.sleep(.8)
def playing():
    a=sh('import -window root -crop 300x200+950+200 rgb:- | md5sum'); time.sleep(.7); return a!=sh('import -window root -crop 300x200+950+200 rgb:- | md5sum')
def space_ok():
    a=playing(); key('space',1); b=playing(); key('space',1); return a!=b
def start(app,js='{"hwDecode":"0"}',wait=20): os.makedirs('/tmp/s',exist_ok=True); sh('pkill -f "[x]term -T CLAUDE"'); sh(f"bash /tmp/try.sh {app} '{js}' {wait} /tmp/s/start.png")
def sheet(ns,o='/tmp/sheet.png',w=900): sh('montage '+' '.join(f'/tmp/s/{n}.png' for n in ns)+f' -tile 2x -geometry {w}x+6+6 {o}')
