import pyopenjtalk,numpy as np
from scipy.signal import resample_poly
L=['おはようございます。','今夜、船が港に着きます。','あなたの弟に本当のことを言ってください。','こんなに美しい場所は見たことがありません。','去年の夏に何があったか覚えていますか。','お金がどこにあるか誰も知りません。','ドアを閉めて座ってください。','彼女は明日戻ってくると言いました。','天気が悪くなってきたので、早く帰りましょう。','手伝ってくれて、ありがとうございます。','駅までの道を教えてください。','この魚はとても美味しいです。','はい、はい、はい、はい、はい、はい。','電話番号は教えられません。','また来週会いましょう。','静かにしてください。']
r=np.random.default_rng(2); out=[np.zeros(16000)]; t=1.0; tl=[]
for rep in range(2):
    for i,s in enumerate(L):
        x,_=pyopenjtalk.tts(s); x=resample_poly(x/32768,1,3); out+= [x,np.zeros(int(16000*1.5))]; tl.append((round(t,2),round(t+len(x)/16000,2),s)); t+=len(x)/16000+1.5
y=np.concatenate(out); y+=r.normal(0,1e-4,len(y)); (np.clip(y,-1,1)*32767).astype('<i2').tofile('ja.raw'); print(len(y)/16000)
import json; json.dump(tl,open('tl.json','w'),ensure_ascii=False)
