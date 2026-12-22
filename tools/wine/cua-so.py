import sys; sys.path.insert(0,'/tmp'); from ui2 import *
A=sys.argv[1]; new='new' in A; pre='n' if new else 'o'; AI=1024 if new else 963
P=lambda: [x for x in stack() if x.startswith('PlayerM')][0]
def front(t): s=stack(); return s[0]==t,s
start(A); act(P())
click(AI,823); time.sleep(.8); shot(pre+'1'); notepad(); act(P()); ck('khung AI: về lại PlayerM, bấm nút Dừng một lần là dừng', (lambda a:(click(450,823),time.sleep(.6),a and not moving())[-1])(moving())); click(450,823); time.sleep(.5)
if not moving(): click(450,823)
key('Escape'); ck('Space dùng được',space(),fg())
click(700,300,3); time.sleep(.6); notepad(); act(P()); shot(pre+'2'); ck('menu chuột phải: về lại, bấm Dừng một lần là dừng',(lambda a:(click(450,823),time.sleep(.6),a and not moving())[-1])(moving())); 
if not moving(): click(450,823)
for k,t in (('g','Tới thời điểm'),('F5','Cài đặt')):
    act(P()); key(k,1.3); g,s=front(t); ck(f'{t}: mở ra ở trước',g,s); print('   chủ:',[x for x in rd()[2].split('|') if x.startswith(t)]); click(1000,68); g,s=front(t); ck(f'{t}: bấm cửa sổ chính, hộp không chìm',g,s); ck(f'{t}: đang mở vẫn dừng / phát được bằng Space',space(),fg()); notepad(); act(P()); s=stack(); ck(f'{t}: sang Notepad rồi về, thấy hộp',t in s and s.index(t)<s.index(P()),s)
    if k=='F5': shot(pre+'3')
    act(t); key('Escape',1); s=stack(); ck(f'{t}: Esc đóng, bàn phím về PlayerM',t not in s and fg()==P(),(fg(),s)); ck('  rồi Space dùng được',space())
act(P()); click(700,400); key("Return",2.5); print("   ",stack()); key("F5",2.5); shot(pre+"7"); g,s=front('Cài đặt'); ck('toàn màn hình: Cài đặt ở trước',g,s); notepad(); s=stack(); ck('toàn màn hình: sang Notepad thì hộp không nằm đè Notepad',s[0].endswith('Notepad'),s); act('phim-a.mp4'); s=stack(); ck('toàn màn hình: về lại thấy hộp',s.index('Cài đặt')<s.index('phim-a.mp4') if 'Cài đặt' in s and 'phim-a.mp4' in s else False,s); act('Cài đặt'); key('Escape',1); act('phim-a.mp4'); key('Escape',1.5)
start(A,libDetached='1'); act(P()); key('F5',1.5); g,s=front('Cài đặt'); ck('danh sách tách riêng: Cài đặt ở trước',g,s); key('Escape',1)
act('Danh sách — PlayerM'); key('F5',1.5); g,s=front('Cài đặt'); ck('danh sách tách riêng, mở từ danh sách: Cài đặt ở trước',g,s); key('Escape',1); s=stack(); ck('  Esc đóng','Cài đặt' not in s,s)
start(A,render='native'); act(P()); shot(pre+'4'); click(1028 if new else 966,822); time.sleep(1.2); g,s=front('Phụ đề AI'); ck('VLC vẽ: khung AI mở ra ở trước',g,s); shot(pre+'5')
click(1150,120); time.sleep(.4); g,s=front("Phụ đề AI"); ck("VLC vẽ: bấm cửa sổ chính, khung không chìm",g,s); notepad(); act(P()); s=stack(); ck("VLC vẽ: sang Notepad rồi về, thấy khung","Phụ đề AI" in s and s.index("Phụ đề AI")<s.index(P()),s); shot(pre+"6"); act("Phụ đề AI"); key("Escape",1); ck("VLC vẽ: Esc đóng, bàn phím về PlayerM",fg()==P(),(fg(),stack()))
